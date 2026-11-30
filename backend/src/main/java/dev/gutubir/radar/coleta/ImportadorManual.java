package dev.gutubir.radar.coleta;

import dev.gutubir.radar.vaga.Vaga;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import org.jsoup.Connection;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.springframework.stereotype.Component;

/**
 * Vaga que o Rafael achou sozinho (LinkedIn, Indeed, site da empresa): ele cola o link e/ou o texto.
 * LinkedIn e Indeed exigem login ou bloqueiam leitura automática, então para eles só aceitamos o texto colado.
 */
@Component
public class ImportadorManual {

    private static final String MSG_COLAR = "Esse site não deixa ler a vaga sem login. Abra a vaga, copie o texto "
            + "(Ctrl+A, Ctrl+C) e cole o texto aqui junto com o link.";

    public Vaga importar(String url, String texto) {
        boolean temUrl = url != null && !url.isBlank();
        boolean temTexto = texto != null && !texto.isBlank();
        if (!temUrl && !temTexto) {
            throw new IllegalArgumentException("Informe o link ou o texto da vaga.");
        }
        String fonte = temUrl ? fontePorUrl(url) : "manual";
        if (!temTexto) {
            if (fonte.equals("linkedin") || fonte.equals("indeed")) {
                throw new BloqueadoException(MSG_COLAR);
            }
            return lerPagina(url.strip(), fonte);
        }
        List<String> linhas = Arrays.stream(texto.strip().split("\\R")).map(String::strip).filter(l -> !l.isEmpty())
                .toList();
        // posts de grupo começam com "🚀 VAGA" ou emojis: o título é a primeira linha que diz algo
        String titulo = TelegramGruposFonte.titulo(texto);
        if (titulo.isEmpty()) {
            titulo = linhas.get(0);
        }
        // "Empresa: X" quando o texto diz; senão a linha logo depois do título (como LinkedIn e Indeed mostram)
        String empresa = TelegramGruposFonte.empresa(texto);
        if (empresa.isEmpty()) {
            String t = titulo;
            int i = java.util.stream.IntStream.range(0, linhas.size()).filter(k -> linhas.get(k).contains(t))
                    .findFirst().orElse(0);
            empresa = linhas.size() > i + 1 ? empresaDaLinha(linhas.get(i + 1)) : "";
        }
        String urlFinal = temUrl ? url.strip() : "manual:" + Integer.toHexString(texto.strip().hashCode());
        return Vaga.nova(fonte, titulo, empresa, cidadeNoTexto(texto), "", modeloNoTexto(texto), urlFinal,
                texto.strip(), publicadaNoTexto(texto, java.time.Instant.now()));
    }

    private static final java.util.regex.Pattern HA_QUANTO = java.util.regex.Pattern.compile(
            "\\bha\\s+(mais\\s+de\\s+)?(\\d+|um|uma)\\s+(minutos?|horas?|dias?|semanas?|mes|meses)\\b");

    /**
     * "há 2 semanas", "Reanunciado há 3 dias", "hoje": como LinkedIn e Indeed mostram a data no texto da vaga.
     * Mês conta como 30 dias. Sem nada disso, null (data desconhecida).
     */
    static java.time.Instant publicadaNoTexto(String texto, java.time.Instant agora) {
        String t = Textos.normalizar(texto);
        java.util.regex.Matcher m = HA_QUANTO.matcher(t);
        if (m.find()) {
            String q = m.group(2);
            long n = q.equals("um") || q.equals("uma") ? 1 : Long.parseLong(q);
            String unidade = m.group(3);
            long dias = unidade.startsWith("semana") ? n * 7
                    : unidade.startsWith("mes") ? n * 30
                    : unidade.startsWith("dia") ? n : 0;
            return agora.minus(java.time.Duration.ofDays(dias));
        }
        // "hoje" solto aparece em descrições ("hoje somos 200 pessoas"): só conta junto de "postada" etc.
        if (java.util.regex.Pattern.compile("\\b(postad[ao]|publicad[ao]|anunciad[ao]|reanunciad[ao])\\s+hoje\\b")
                .matcher(t).find()) {
            return agora;
        }
        return null;
    }

    static String fontePorUrl(String url) {
        String u = Textos.normalizar(url);
        if (u.contains("linkedin.com")) {
            return "linkedin";
        }
        if (u.contains("indeed.com")) {
            return "indeed";
        }
        if (u.contains("gupy.io")) {
            return "gupy";
        }
        return "manual";
    }

    private Vaga lerPagina(String url, String fonte) {
        Document doc;
        try {
            Connection.Response resp = Jsoup.connect(url).userAgent("radar-vagas/0.1 (uso pessoal)").timeout(20_000)
                    .ignoreHttpErrors(true).execute();
            if (resp.statusCode() != 200) {
                throw new BloqueadoException("O site respondeu HTTP " + resp.statusCode() + ". " + MSG_COLAR);
            }
            doc = resp.parse();
        } catch (IOException e) {
            throw new BloqueadoException("Não consegui abrir o link (" + e.getMessage() + "). " + MSG_COLAR);
        }
        String corpo = doc.body() == null ? "" : Textos.htmlParaTexto(doc.body().html());
        String n = Textos.normalizar(corpo);
        if (corpo.length() < 300 || (n.contains("captcha") || n.contains("faca login") || n.contains("sign in"))
                && corpo.length() < 2000) {
            throw new BloqueadoException(MSG_COLAR);
        }
        Element h1 = doc.selectFirst("h1");
        String titulo = h1 != null && !h1.text().isBlank() ? h1.text().strip() : doc.title().strip();
        return Vaga.nova(fonte, titulo, "", cidadeNoTexto(corpo), "", modeloNoTexto(corpo), url, corpo, null);
    }

    private static String empresaDaLinha(String linha) {
        String e = linha.split("·| - | \\| ")[0].strip();
        return e.length() <= 60 ? e : "";
    }

    static String modeloNoTexto(String texto) {
        String t = Textos.normalizar(texto);
        if (t.contains("hibrid")) {
            return "hibrido";
        }
        if (t.contains("remot") || t.contains("home office") || t.contains("home-office")) {
            return "remoto";
        }
        return "presencial";
    }

    static String cidadeNoTexto(String texto) {
        String t = Textos.normalizar(texto);
        String[] nomes = {"Florianópolis", "São José", "Palhoça", "Biguaçu", "Santo Amaro da Imperatriz"};
        for (String nome : nomes) {
            if (t.contains(Textos.normalizar(nome))) {
                return nome;
            }
        }
        return "";
    }
}
