package dev.gutubir.radar.coleta;

import dev.gutubir.radar.Segredos;
import dev.gutubir.radar.salario.EstimadorSalario;
import dev.gutubir.radar.salario.Salario;
import dev.gutubir.radar.vaga.Faixa;
import dev.gutubir.radar.vaga.Vaga;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Aviso no celular depois da coleta automática: as vagas novas que combinam ou estão quase lá, pelo Telegram e/ou
 * por um webhook do Discord. Cada canal só liga com a chave no .env (TELEGRAM_BOT_TOKEN, DISCORD_WEBHOOK_URL).
 * O chat do Telegram vem de TELEGRAM_CHAT_ID ou é descoberto pela primeira mensagem mandada ao bot.
 */
@Component
public class NotificacaoCelular {

    /** Vagas por mensagem: o Discord aceita até 10 cartões; o resto vira "e mais N no Radar". */
    static final int MAXIMO = 10;

    /** POST de JSON. Trocado nos testes. */
    @FunctionalInterface
    interface Http {
        String post(URI uri, String json) throws IOException, InterruptedException;
    }

    private static final Logger log = LoggerFactory.getLogger(NotificacaoCelular.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String TELEGRAM = "https://api.telegram.org/bot";

    private final Path env;
    private final Path chatSalvo;
    private final EstimadorSalario salario;
    private final Http http;

    @Autowired
    public NotificacaoCelular(@Value("${radar.home:.}") String home, EstimadorSalario salario) {
        this(home, salario, padrao());
    }

    NotificacaoCelular(String home, EstimadorSalario salario, Http http) {
        this.env = Path.of(home, ".env");
        this.chatSalvo = Path.of(home, "dados", "telegram-chat.txt");
        this.salario = salario;
        this.http = http;
    }

    /** Combina primeiro, depois quase lá; as de fora não avisam. */
    public static List<Vaga> escolher(List<Vaga> novas) {
        return novas.stream().filter(v -> v.faixa() == Faixa.COMBINA || v.faixa() == Faixa.PARCIAL)
                .sorted(Comparator.comparing(v -> v.faixa() == Faixa.COMBINA ? 0 : 1)).toList();
    }

    /** Depois da coleta automática. Erro de envio só vai para o log: nunca derruba a coleta. */
    public void avisar(ResultadoColeta r) {
        if (r == null) {
            return;
        }
        List<Vaga> vagas = escolher(r.vagasNovas());
        if (!vagas.isEmpty()) {
            enviar(vagas, false);
        }
    }

    /** Envia para cada canal configurado; devolve canal -> "ok" ou o erro. Vazio = nenhum canal no .env. */
    public Map<String, String> enviar(List<Vaga> vagas, boolean teste) {
        Map<String, String> out = new LinkedHashMap<>();
        String token = chave("TELEGRAM_BOT_TOKEN");
        if (token != null) {
            out.put("telegram", tentar(() -> telegram(token, vagas, teste)));
        }
        String webhook = chave("DISCORD_WEBHOOK_URL");
        if (webhook != null) {
            out.put("discord", tentar(() -> http.post(URI.create(webhook), discord(vagas, teste, this::salario))));
        }
        return out;
    }

    private interface Envio {
        void rodar() throws Exception;
    }

    private String tentar(Envio e) {
        try {
            e.rodar();
            return "ok";
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return "interrompido";
        } catch (Exception ex) {
            log.warn("Aviso no celular falhou: {}", ex.getMessage());
            return ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        }
    }

    private void telegram(String token, List<Vaga> vagas, boolean teste) throws Exception {
        var corpo = JSON.createObjectNode().put("chat_id", chatTelegram(token))
                .put("text", textoTelegram(vagas, teste, this::salario))
                .put("parse_mode", "HTML").put("disable_web_page_preview", true);
        http.post(URI.create(TELEGRAM + token + "/sendMessage"), corpo.toString());
    }

    /** TELEGRAM_CHAT_ID, o chat já descoberto, ou o da última conversa privada com o bot (e guarda). */
    String chatTelegram(String token) throws Exception {
        String chat = chave("TELEGRAM_CHAT_ID");
        if (chat != null) {
            return chat;
        }
        if (Files.exists(chatSalvo)) {
            return Files.readString(chatSalvo).strip();
        }
        JsonNode resp = JSON.readTree(http.post(URI.create(TELEGRAM + token + "/getUpdates"), "{}"));
        String achado = null;
        for (JsonNode u : resp.path("result")) {
            JsonNode c = u.path("message").path("chat");
            if ("private".equals(c.path("type").asString(""))) {
                achado = c.path("id").asString();
            }
        }
        if (achado == null) {
            throw new IOException("mande qualquer mensagem para o seu bot no Telegram e tente de novo");
        }
        Files.createDirectories(chatSalvo.getParent());
        Files.writeString(chatSalvo, achado);
        return achado;
    }

    static String textoTelegram(List<Vaga> vagas, boolean teste, Function<Vaga, String> salario) {
        StringBuilder s = new StringBuilder(teste ? "🧪 <b>Teste do Radar de Vagas</b>\n" : "")
                .append("🔔 <b>").append(titulo(vagas)).append("</b>\n");
        Faixa atual = null;
        for (Vaga v : vagas.subList(0, Math.min(MAXIMO, vagas.size()))) {
            if (v.faixa() != atual) {
                atual = v.faixa();
                s.append("\n").append(atual == Faixa.COMBINA ? "✅ <b>Combina</b>" : "🟡 <b>Quase lá</b>").append("\n");
            }
            s.append("\n<b>").append(html(v.titulo())).append("</b>\n").append(html(linha(v, salario))).append("\n");
            if (v.faixa() == Faixa.PARCIAL && !v.faltando().isEmpty()) {
                s.append("Falta: ").append(html(String.join(", ", v.faltando()))).append("\n");
            }
            s.append("<a href=\"").append(html(v.url())).append("\">Abrir vaga</a>\n");
        }
        if (vagas.size() > MAXIMO) {
            s.append("\nE mais ").append(vagas.size() - MAXIMO).append(" no Radar.");
        }
        return s.toString();
    }

    static String discord(List<Vaga> vagas, boolean teste, Function<Vaga, String> salario) {
        var raiz = JSON.createObjectNode();
        String resto = vagas.size() > MAXIMO ? "\nE mais " + (vagas.size() - MAXIMO) + " no Radar." : "";
        raiz.put("content", (teste ? "🧪 Teste do Radar de Vagas\n" : "") + "🔔 **" + titulo(vagas) + "**" + resto);
        var embeds = raiz.putArray("embeds");
        for (Vaga v : vagas.subList(0, Math.min(MAXIMO, vagas.size()))) {
            boolean combina = v.faixa() == Faixa.COMBINA;
            String desc = (combina ? "✅ Combina" : "🟡 Quase lá") + "\n" + linha(v, salario);
            if (!combina && !v.faltando().isEmpty()) {
                desc += "\nFalta: " + String.join(", ", v.faltando());
            }
            embeds.addObject().put("title", corta(v.titulo(), 250)).put("url", v.url()).put("description", desc)
                    .put("color", combina ? 0x2E9E5B : 0xE0A526);
        }
        return raiz.toString();
    }

    private static String titulo(List<Vaga> vagas) {
        return vagas.size() == 1 ? "1 vaga nova no Radar" : vagas.size() + " vagas novas no Radar";
    }

    /** "DB1 Group · Remoto · R$ 3.000 a 5.000 (estimativa)". */
    private static String linha(Vaga v, Function<Vaga, String> salario) {
        List<String> partes = new ArrayList<>();
        if (v.empresa() != null && !v.empresa().isBlank()) {
            partes.add(v.empresa());
        }
        partes.add(local(v));
        String s = salario.apply(v);
        if (s != null) {
            partes.add(s);
        }
        return String.join(" · ", partes);
    }

    private static String local(Vaga v) {
        String cidade = v.cidade() == null || v.cidade().isBlank() ? "" : " em " + v.cidade();
        return switch (v.modelo() == null ? "" : v.modelo()) {
            case "remoto" -> "Remoto";
            case "hibrido" -> "Híbrido" + cidade;
            default -> "Presencial" + cidade;
        };
    }

    private String salario(Vaga v) {
        try {
            Salario s = salario.estimar(v);
            NumberFormat n = NumberFormat.getIntegerInstance(Locale.forLanguageTag("pt-BR"));
            String faixa = s.min() == s.max() ? "R$ " + n.format(s.min())
                    : "R$ " + n.format(s.min()) + " a " + n.format(s.max());
            return faixa + (s.informado() ? "" : " (estimativa)");
        } catch (Exception e) {
            return null;
        }
    }

    private static String html(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String corta(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }

    private String chave(String nome) {
        return Segredos.ler(env, nome);
    }

    private static Http padrao() {
        HttpClient[] cliente = new HttpClient[1];
        return (uri, json) -> {
            synchronized (cliente) {
                if (cliente[0] == null) {
                    cliente[0] = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
                }
            }
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(30))
                    .header("Content-Type", "application/json").header("User-Agent", HttpJson.USER_AGENT)
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8)).build();
            HttpResponse<String> resp = cliente[0].send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() / 100 != 2) {
                // a URL tem o token: a mensagem de erro leva só o site, o código e a explicação do site
                throw new IOException(uri.getHost() + " respondeu HTTP " + resp.statusCode() + explicacao(resp.body()));
            }
            return resp.body();
        };
    }

    private static String explicacao(String corpo) {
        try {
            String d = JSON.readTree(corpo).path("description").asString("");
            return d.isEmpty() ? "" : " (" + d + ")";
        } catch (Exception e) {
            return "";
        }
    }
}
