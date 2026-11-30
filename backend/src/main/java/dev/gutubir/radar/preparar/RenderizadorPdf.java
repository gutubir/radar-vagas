package dev.gutubir.radar.preparar;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import dev.gutubir.radar.perfil.Perfil;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/** Gera o PDF do currículo com o mesmo jeitão do currículo atual do Rafael. */
@Component
public class RenderizadorPdf {

    private static final String[] MESES = {"Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out",
            "Nov", "Dez"};

    private static final String CSS = """
            @page { size: A4; margin: 16mm 15mm; }
            body { font-family: Helvetica, Arial, sans-serif; font-size: 10pt; color: #111; line-height: 1.35; }
            h1 { text-align: center; font-size: 20pt; margin: 0 0 4pt 0; letter-spacing: 0.5pt; }
            .contato { text-align: center; font-size: 9pt; margin-bottom: 8pt; }
            .contato span { margin: 0 5pt; }
            h2 { font-size: 11pt; text-transform: uppercase; border-bottom: 1px solid #333; padding-bottom: 2pt;
                 margin: 12pt 0 5pt 0; }
            .linha { width: 100%; }
            .linha td { padding: 0; vertical-align: top; }
            .dir { text-align: right; white-space: nowrap; }
            .org { color: #4f63d8; font-weight: bold; }
            .cargo { font-style: italic; font-weight: bold; }
            ul { margin: 2pt 0 6pt 0; padding-left: 14pt; }
            li { margin-bottom: 1pt; }
            .item { margin-bottom: 5pt; }
            .rotulo { color: #4f63d8; font-weight: bold; font-style: italic; }
            .resumo { margin: 0; }
            .habilidades { margin: 0 0 1pt 0; }
            .links { font-size: 9pt; color: #333; }
            """;

    public byte[] gerar(CurriculoAdaptado cv) {
        String html = html(cv);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PdfRendererBuilder b = new PdfRendererBuilder();
            b.useFastMode();
            b.withHtmlContent(html, null);
            b.toStream(out);
            b.run();
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    String html(CurriculoAdaptado cv) {
        StringBuilder h = new StringBuilder();
        h.append("<!DOCTYPE html><html><head><meta charset=\"UTF-8\"/><style>").append(CSS)
                .append("</style></head><body>");
        Perfil.Contato c = cv.contato();
        h.append("<h1>").append(esc(c.nome().toUpperCase())).append("</h1>");
        List<String> contato = new ArrayList<>();
        adicionar(contato, c.cidade());
        adicionar(contato, c.telefone());
        adicionar(contato, c.email());
        adicionar(contato, semProtocolo(c.github()));
        if (c.linkedin() != null && c.linkedin().replace("https://www.linkedin.com/in/", "").length() > 1) {
            adicionar(contato, semProtocolo(c.linkedin()));
        }
        h.append("<div class=\"contato\">");
        contato.forEach(x -> h.append("<span>").append(esc(x)).append("</span>"));
        h.append("</div>");

        if (cv.resumo() != null && !cv.resumo().isBlank()) {
            h.append("<h2>Resumo</h2><p class=\"resumo\">").append(esc(cv.resumo())).append("</p>");
        }

        h.append("<h2>Formação acadêmica</h2>");
        for (Perfil.Formacao f : cv.formacao()) {
            linha(h, "<span class=\"org\">" + esc(f.instituicao()) + "</span>", periodo(f.inicio(), f.fim()));
            h.append("<div class=\"cargo\">").append(esc(f.curso())).append("</div>");
        }

        h.append("<h2>Habilidades técnicas</h2>");
        // uma linha por tipo: "Linguagens: Java, Python · ..."
        java.util.Map<String, List<String>> grupos = new java.util.LinkedHashMap<>();
        for (CurriculoAdaptado.Habilidade s : cv.habilidades()) {
            String r = MontadorCurriculo.rotuloNivel(s.nivel());
            grupos.computeIfAbsent(s.tituloGrupo(), k -> new ArrayList<>())
                    .add(esc(s.nome()) + (r.isEmpty() ? "" : " (" + r + ")"));
        }
        for (var g : grupos.entrySet()) {
            h.append("<p class=\"habilidades\"><b>").append(esc(g.getKey())).append(":</b> ")
                    .append(String.join(", ", g.getValue())).append("</p>");
        }

        h.append("<h2>Projetos</h2>");
        for (Perfil.Projeto p : cv.projetos()) {
            h.append("<div class=\"item\"><span class=\"org\">").append(esc(p.nome())).append("</span>");
            if (p.contexto() != null && !p.contexto().isBlank()) {
                h.append(" <span class=\"cargo\">— ").append(esc(p.contexto())).append("</span>");
            }
            h.append("<ul><li>").append(esc(p.descricao())).append("</li>");
            if (!p.tecnologias().isEmpty()) {
                h.append("<li><b>Tecnologias:</b> ").append(esc(String.join(", ", p.tecnologias()))).append("</li>");
            }
            if (!p.links().isEmpty()) {
                h.append("<li class=\"links\">").append(esc(String.join("  ·  ",
                        p.links().stream().map(RenderizadorPdf::semProtocolo).toList()))).append("</li>");
            }
            h.append("</ul></div>");
        }

        h.append("<h2>Experiência profissional</h2>");
        for (Perfil.Experiencia e : cv.experiencias()) {
            h.append("<div class=\"item\">");
            linha(h, "<span class=\"org\">" + esc(e.empresa()) + "</span> — <span class=\"cargo\">"
                    + esc(e.cargo()) + "</span>", periodo(e.inicio(), e.fim()));
            if (!e.bullets().isEmpty()) {
                h.append("<ul>");
                e.bullets().forEach(b -> h.append("<li>").append(esc(b)).append("</li>"));
                h.append("</ul>");
            }
            h.append("</div>");
        }

        if (!cv.idiomas().isEmpty()) {
            h.append("<h2>Idiomas</h2><p class=\"resumo\">").append(esc(String.join(" · ", cv.idiomas())))
                    .append("</p>");
        }
        if (!cv.complementares().isEmpty()) {
            h.append("<h2>Conhecimentos complementares</h2><p class=\"resumo\">")
                    .append(esc(String.join(" · ", cv.complementares()))).append("</p>");
        }
        h.append("</body></html>");
        return h.toString();
    }

    private static void linha(StringBuilder h, String esquerda, String direita) {
        h.append("<table class=\"linha\"><tr><td>").append(esquerda).append("</td><td class=\"dir\">")
                .append(esc(direita)).append("</td></tr></table>");
    }

    static String periodo(String inicio, String fim) {
        return data(inicio) + " - " + data(fim);
    }

    static String data(String d) {
        if (d == null || d.isBlank()) {
            return "";
        }
        if (d.equalsIgnoreCase("atual") || d.equalsIgnoreCase("presente")) {
            return "Presente";
        }
        String[] p = d.split("-");
        try {
            if (p.length >= 2) {
                return MESES[Integer.parseInt(p[1]) - 1] + " " + p[0];
            }
        } catch (RuntimeException ignorada) {
            // formato livre
        }
        return d;
    }

    private static void adicionar(List<String> l, String s) {
        if (s != null && !s.isBlank()) {
            l.add(s.strip());
        }
    }

    private static String semProtocolo(String url) {
        return url == null ? "" : url.replaceFirst("^https?://(www\\.)?", "");
    }

    static String esc(String s) {
        if (s == null) {
            return "";
        }
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
