package dev.gutubir.radar.coleta;

import dev.gutubir.radar.Segredos;
import dev.gutubir.radar.vaga.Vaga;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Grupos e canais do Telegram (como a Comunidade Café Bugado), lidos com a conta do próprio usuário pelo script
 * scripts/telegram_grupos.py (Telethon). Grupo não tem página pública: só dá para ler entrando na conta. Liga só depois
 * do login (dados/telegram.session) e com algum grupo em grupos-telegram.txt. Cada mensagem que parece vaga vira uma
 * vaga; uma mensagem com várias vagas, cada uma com o próprio link, vira várias.
 */
@Component
public class TelegramGruposFonte implements FonteVagas {

    static final String SCRIPT = "scripts/telegram_grupos.py";
    static final String LISTA = "grupos-telegram.txt";
    static final long LIMITE_SEGUNDOS = 180;

    /** Roda o script e devolve o JSON que ele imprime. Trocado nos testes. */
    @FunctionalInterface
    interface Script {
        String ler() throws IOException, InterruptedException;
    }

    private static final Logger log = LoggerFactory.getLogger(TelegramGruposFonte.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Pattern PARECE_VAGA = Pattern.compile("\\b(vagas?|oportunidades?|contratando|contrata"
            + "|estagi\\w*|junior|jr|trainee|desenvolvedor\\w*|developer|programador\\w*|hiring)\\b");
    private static final Pattern LINK = Pattern.compile("https?://[^\\s<>()\"']+");
    /** Links de grupos e canais, que não são a página da vaga. */
    private static final String TELEGRAM = "https?://(t\\.me|telegram\\.me|chat\\.whatsapp\\.com)/.*";
    private static final Pattern EMPRESA = Pattern.compile("(?im)^\\W*empresa\\s*[:\\-–]\\s*(.+)$");
    /** Linhas de abertura que não servem de título ("🚨 VAGA", "Oportunidade!", "#vagas"). */
    private static final Pattern TITULO_GENERICO = Pattern.compile(
            "^(nova |novas )?(vagas?|oportunidades?|bom dia|boa tarde|boa noite|ola|oi|pessoal|galera)( \\w+)?$");

    private final Path home;
    private final Script script;

    @Autowired
    public TelegramGruposFonte(@Value("${radar.home:.}") String home) {
        this(home, null);
    }

    TelegramGruposFonte(String home, Script script) {
        this.home = Path.of(home);
        this.script = script != null ? script : this::rodarScript;
    }

    @Override
    public String nome() {
        return "telegram";
    }

    /** Só depois do login e com a lista de grupos: sem isso, a coleta nem chama o Python. */
    @Override
    public boolean ativa() {
        return Files.exists(home.resolve("dados/telegram.session")) && Files.exists(home.resolve(LISTA))
                && Segredos.ler(home.resolve(".env"), "TELEGRAM_API_ID") != null;
    }

    @Override
    public List<Vaga> buscar() throws IOException, InterruptedException {
        JsonNode raiz = JSON.readTree(script.ler());
        List<String> erros = new ArrayList<>();
        raiz.path("erros").forEach(e -> erros.add(e.asString()));
        if (!erros.isEmpty()) {
            log.warn("Telegram: {}", erros);
        }
        List<Vaga> out = new ArrayList<>();
        for (JsonNode m : raiz.path("mensagens")) {
            out.addAll(vagas(m));
        }
        if (out.isEmpty() && !erros.isEmpty() && raiz.path("mensagens").isEmpty()) {
            throw new IOException("Telegram: " + String.join("; ", erros));
        }
        return out;
    }

    private String rodarScript() throws IOException, InterruptedException {
        String python = System.getenv().getOrDefault("RADAR_PYTHON", "python");
        Path saida = Files.createTempFile(home.resolve("dados"), "telegram-", ".json");
        Path erro = Files.createTempFile(home.resolve("dados"), "telegram-", ".log");
        try {
            Process p = new ProcessBuilder(python, SCRIPT, "ler").directory(home.toFile())
                    .redirectOutput(saida.toFile()).redirectError(erro.toFile()).start();
            if (!p.waitFor(LIMITE_SEGUNDOS, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new IOException("o Telegram demorou mais de " + LIMITE_SEGUNDOS + " s");
            }
            if (p.exitValue() != 0) {
                List<String> linhas = Files.readAllLines(erro, StandardCharsets.UTF_8);
                throw new IOException(linhas.isEmpty() ? "o script do Telegram falhou" : linhas.get(linhas.size() - 1).strip());
            }
            return Files.readString(saida, StandardCharsets.UTF_8);
        } finally {
            Files.deleteIfExists(saida);
            Files.deleteIfExists(erro);
        }
    }

    /** Uma mensagem → vagas. Mensagem com vários blocos, cada um com o próprio link, vira uma vaga por bloco. */
    static List<Vaga> vagas(JsonNode m) {
        String texto = m.path("texto").asString("").replace("\r", "");
        if (!PARECE_VAGA.matcher(Textos.normalizar(texto)).find()) {
            return List.of();
        }
        List<String> links = new ArrayList<>();
        m.path("links").forEach(l -> links.add(l.asString()));
        Instant data = data(m.path("data").asString(""));
        String linkMensagem = m.path("link").asString("");
        String grupo = m.path("nomeGrupo").asString(m.path("grupo").asString(""));

        // "🔹 1. Cargo / Empresa: / link" em sequência: a mensagem inteira já parece vaga, então cada item entra
        List<String> itens = itensNumerados(texto);
        if (itens.size() >= 2) {
            List<Vaga> out = new ArrayList<>();
            for (String item : itens) {
                Vaga v = vaga(item, linksDe(item), data, linkMensagem, grupo);
                if (v != null) {
                    out.add(v);
                }
            }
            if (!out.isEmpty()) {
                return out;
            }
        }
        List<String> blocos = blocosComLink(texto);
        if (blocos.size() >= 2) {
            List<Vaga> out = new ArrayList<>();
            for (String b : blocos) {
                Vaga v = vaga(b, linksDe(b), data, linkMensagem, grupo);
                if (v != null && PARECE_VAGA.matcher(Textos.normalizar(b)).find()) {
                    out.add(v);
                }
            }
            if (!out.isEmpty()) {
                return out;
            }
        }
        Vaga v = vaga(texto, links, data, linkMensagem, grupo);
        return v == null ? List.of() : List.of(v);
    }

    /** Blocos separados por linha em branco que têm link próprio (listas "7 vagas da semana"). */
    static List<String> blocosComLink(String texto) {
        List<String> out = new ArrayList<>();
        for (String b : texto.split("\\n\\s*\\n")) {
            boolean linkDeVaga = linksDe(b).stream().anyMatch(l -> !l.matches(TELEGRAM));
            if (linkDeVaga && !titulo(b).isEmpty()) {
                out.add(b.strip());
            }
        }
        return out;
    }

    /** Linha que abre um item de lista: "🔹 1. Cargo", "2) Cargo", "• 3. Cargo". */
    private static final Pattern INICIO_ITEM = Pattern.compile(
            "^[\\s\\p{So}\\x{FE0F}•▪►*\\-]*\\d{1,2}[.)]\\s+\\S.*$");
    private static final Pattern NUMERO_ITEM = Pattern.compile("^\\d{1,2}[.)]\\s+");

    /**
     * Itens de uma lista numerada sem linha em branco entre eles ("VAGAS DE TECNOLOGIA | NÍVEL JÚNIOR"), cada um
     * com o próprio link de vaga. O cabeçalho antes do primeiro item fica de fora.
     */
    static List<String> itensNumerados(String texto) {
        List<String> itens = new ArrayList<>();
        StringBuilder atual = null;
        for (String linha : texto.split("\\n")) {
            if (INICIO_ITEM.matcher(linha).matches()) {
                if (atual != null) {
                    itens.add(atual.toString().strip());
                }
                atual = new StringBuilder();
            }
            if (atual != null) {
                atual.append(linha).append('\n');
            }
        }
        if (atual != null) {
            itens.add(atual.toString().strip());
        }
        return itens.stream()
                .filter(i -> linksDe(i).stream().anyMatch(l -> !l.matches(TELEGRAM)) && !titulo(i).isEmpty())
                .toList();
    }

    private static List<String> linksDe(String texto) {
        List<String> out = new ArrayList<>();
        Matcher l = LINK.matcher(texto);
        while (l.find()) {
            out.add(l.group());
        }
        return out;
    }

    static Vaga vaga(String texto, List<String> links, Instant data, String linkMensagem, String grupo) {
        String titulo = titulo(texto);
        if (titulo.isEmpty()) {
            return null;
        }
        // o link da candidatura, não o de outro grupo ou canal do Telegram
        String url = links.stream().filter(l -> !l.matches(TELEGRAM))
                .findFirst().orElse(linkMensagem);
        if (url.isEmpty()) {
            return null;
        }
        String n = Textos.normalizar(texto);
        String modelo = n.matches("(?s).*\\b(remot\\w*|home ?office|anywhere)\\b.*") ? "remoto"
                : n.matches("(?s).*\\b(hibrid\\w*|hybrid)\\b.*") ? "hibrido" : "presencial";
        String cidade = "";
        for (String c : FiltroVagas.CIDADES) {
            if (n.contains(c)) {
                cidade = c.equals("florianopolis") ? "Florianópolis" : capitalizar(c);
                break;
            }
        }
        Matcher e = EMPRESA.matcher(texto);
        String empresa = e.find() ? limpar(e.group(1)) : "";
        String descricao = texto.strip() + (linkMensagem.isEmpty() ? "" : "\n\nPostada no Telegram (" + grupo + "): "
                + linkMensagem);
        return Vaga.nova("telegram", titulo, empresa, modelo.equals("remoto") ? "" : cidade, "", modelo, url,
                descricao, data);
    }

    /** O nome depois de "Empresa:", ou vazio. */
    public static String empresa(String texto) {
        Matcher e = EMPRESA.matcher(texto);
        return e.find() ? limpar(e.group(1)) : "";
    }

    /** A primeira linha que diz algo: sem emojis, hashtags, markdown e links; nem só "VAGA" ou "Bom dia". */
    public static String titulo(String texto) {
        for (String linha : texto.split("\\n")) {
            String l = NUMERO_ITEM.matcher(limpar(LINK.matcher(linha).replaceAll(""))).replaceFirst("");
            String n = Textos.normalizar(l).replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").strip();
            if (n.length() >= 6 && !TITULO_GENERICO.matcher(n).matches()) {
                return l.length() > 150 ? l.substring(0, 149) + "…" : l;
            }
        }
        return "";
    }

    /** Tira emojis, #hashtags, *negrito*, `código`, rótulos como "Vaga:" e espaços sobrando. */
    static String limpar(String s) {
        String t = s.replaceAll("#\\S+", " ")
                .replaceAll("[\\p{So}\\p{Sk}\\p{Cs}\\x{FE0F}\\x{200D}*_`~|>•▪►▶✅]", " ")
                .replaceAll("\\\\([()\\-.!])", "$1")
                .replaceAll("\\s+", " ").strip()
                .replaceAll("(?i)^(vaga|cargo|t[ií]tulo|oportunidade|posi[cç][aã]o)\\s*[:\\-–]\\s*", "")
                .replaceAll("^[\\s:\\-–]+|[\\s:\\-–]+$", "");
        return t.strip();
    }

    private static String capitalizar(String s) {
        StringBuilder b = new StringBuilder();
        for (String p : s.split(" ")) {
            b.append(b.isEmpty() ? "" : " ").append(p.substring(0, 1).toUpperCase(Locale.ROOT)).append(p.substring(1));
        }
        return b.toString().replace("Sao Jose", "São José").replace("Palhoca", "Palhoça").replace("Biguacu", "Biguaçu");
    }

    private static Instant data(String s) {
        try {
            return s.isEmpty() ? null : OffsetDateTime.parse(s).toInstant();
        } catch (Exception e) {
            return null;
        }
    }
}
