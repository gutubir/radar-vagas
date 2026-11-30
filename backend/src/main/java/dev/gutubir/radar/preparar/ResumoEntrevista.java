package dev.gutubir.radar.preparar;

import dev.gutubir.radar.coleta.Textos;
import dev.gutubir.radar.perfil.Nivel;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.vaga.Vaga;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Cola para a entrevista, montada só com o que está no perfil e na vaga (sem IA): o que a vaga pede e o quanto você
 * sabe de cada coisa, o que citar dos seus projetos e experiências, o que revisar antes e perguntas para levar.
 */
public final class ResumoEntrevista {

    /** {@code nivel}: "usa", "básico", "estudando" ou "não tem". */
    public record Tech(String nome, String nivel) {}

    public record Citar(String nome, List<String> tecnologias, String descricao) {}

    public record Resumo(List<Tech> pede, List<String> diferenciais, List<Citar> citar, List<String> revisar,
            List<String> perguntas) {}

    static final List<String> PERGUNTAS = List.of(
            "Como é o dia a dia de uma pessoa júnior no time? Quem acompanha e revisa o trabalho?",
            "O que eu faria nos primeiros meses, e quais tecnologias usaria mais?",
            "Como vocês medem se a pessoa está indo bem no começo?",
            "Quais são os próximos passos do processo e o prazo de retorno?");

    private ResumoEntrevista() {
    }

    public static Resumo montar(Perfil perfil, Vaga v) {
        List<Tech> pede = new ArrayList<>();
        List<String> revisar = new ArrayList<>();
        for (String t : v.obrigatorias()) {
            Optional<Nivel> n = perfil.nivelDe(t);
            String nivel = n.map(x -> switch (x) {
                case USA -> "usa";
                case BASICO -> "básico";
                case ESTUDO -> "estudando";
            }).orElse("não tem");
            pede.add(new Tech(t, nivel));
            if (n.isEmpty() || n.get() != Nivel.USA) {
                revisar.add(t);
            }
        }
        for (String t : v.desejaveis()) {
            if (perfil.nivelDe(t).isEmpty() && !revisar.contains(t)) {
                revisar.add(t);
            }
        }
        Set<String> daVaga = new LinkedHashSet<>();
        v.obrigatorias().forEach(t -> daVaga.add(t.toLowerCase()));
        v.desejaveis().forEach(t -> daVaga.add(t.toLowerCase()));

        record Pontuado(Citar c, int pontos) {}
        List<Pontuado> candidatos = new ArrayList<>();
        for (Perfil.Projeto p : perfil.projetos()) {
            List<String> comuns = comuns(daVaga, p.tecnologias(), p.nome() + " " + p.descricao());
            candidatos.add(new Pontuado(new Citar(p.nome(), comuns, p.descricao()), comuns.size()));
        }
        for (Perfil.Experiencia x : perfil.experiencias()) {
            List<String> comuns = comuns(daVaga, x.tecnologias(), String.join(" ", x.bullets()));
            String nome = x.cargo() + " na " + x.empresa();
            String desc = x.bullets().isEmpty() ? "" : x.bullets().get(0);
            candidatos.add(new Pontuado(new Citar(nome, comuns, desc), comuns.size()));
        }
        List<Citar> citar = candidatos.stream().filter(p -> p.pontos() > 0)
                .sorted(Comparator.comparingInt(Pontuado::pontos).reversed()).limit(3).map(Pontuado::c).toList();
        if (citar.isEmpty()) {
            citar = perfil.projetos().stream().limit(2)
                    .map(p -> new Citar(p.nome(), p.tecnologias(), p.descricao())).toList();
        }
        return new Resumo(pede, v.desejaveis(), citar, revisar, PERGUNTAS);
    }

    /** As tecnologias da vaga que aparecem na lista do projeto ou no texto dele, na ordem da vaga. */
    private static List<String> comuns(Set<String> daVaga, List<String> techs, String texto) {
        String t = " " + Textos.normalizar(texto == null ? "" : texto) + " ";
        List<String> out = new ArrayList<>();
        for (String alvo : daVaga) {
            boolean naLista = techs.stream().anyMatch(x -> x.equalsIgnoreCase(alvo));
            boolean noTexto = t.contains(" " + Textos.normalizar(alvo) + " ");
            if (naLista || noTexto) {
                techs.stream().filter(x -> x.equalsIgnoreCase(alvo)).findFirst().ifPresentOrElse(out::add,
                        () -> out.add(alvo));
            }
        }
        return out;
    }

    /** A mensagem do Telegram (HTML). */
    public static String telegram(Vaga v, Resumo r) {
        StringBuilder s = new StringBuilder("🗣 <b>Entrevista: ").append(h(v.titulo())).append("</b>");
        if (v.empresa() != null && !v.empresa().isBlank()) {
            s.append(" na <b>").append(h(v.empresa())).append("</b>");
        }
        s.append("\nUma cola para revisar antes.\n");
        if (!r.pede().isEmpty()) {
            s.append("\n<b>O que a vaga pede</b>\n");
            for (Tech t : r.pede()) {
                String marca = switch (t.nivel()) {
                    case "usa" -> "✅";
                    case "básico" -> "🟢";
                    case "estudando" -> "📘";
                    default -> "❌";
                };
                s.append(marca).append(" ").append(h(t.nome())).append(" (").append(t.nivel()).append(")\n");
            }
        }
        if (!r.diferenciais().isEmpty()) {
            s.append("Diferenciais: ").append(h(String.join(", ", r.diferenciais()))).append("\n");
        }
        if (!r.citar().isEmpty()) {
            s.append("\n<b>O que contar de você</b>\n");
            for (Citar c : r.citar()) {
                s.append("• <b>").append(h(c.nome())).append("</b>");
                if (!c.tecnologias().isEmpty()) {
                    s.append(" (").append(h(String.join(", ", c.tecnologias()))).append(")");
                }
                if (c.descricao() != null && !c.descricao().isBlank()) {
                    s.append(": ").append(h(curto(c.descricao(), 160)));
                }
                s.append("\n");
            }
        }
        if (!r.revisar().isEmpty()) {
            s.append("\n<b>Revisar antes</b>\n").append(h(String.join(", ", r.revisar())))
                    .append("\nSe perguntarem, diga com sinceridade o que já estudou e como aprende rápido.\n");
        }
        s.append("\n<b>Perguntas para levar</b>\n");
        r.perguntas().forEach(p -> s.append("• ").append(h(p)).append("\n"));
        if (v.url().startsWith("http")) {
            s.append("\n<a href=\"").append(h(v.url())).append("\">Abrir vaga</a>");
        }
        return s.toString().strip();
    }

    private static String curto(String s, int max) {
        String t = s.strip().replaceAll("\\s+", " ");
        return t.length() <= max ? t : t.substring(0, max - 1) + "…";
    }

    private static String h(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
