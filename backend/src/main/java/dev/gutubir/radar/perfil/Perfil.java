package dev.gutubir.radar.perfil;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/** Fonte da verdade: nada entra em currículo ou resposta que não esteja aqui. */
public record Perfil(
        Contato contato,
        String resumo,
        List<Formacao> formacao,
        List<Experiencia> experiencias,
        List<Projeto> projetos,
        Map<String, Nivel> habilidades,
        List<String> idiomas,
        List<String> complementares,
        Respostas respostas,
        List<String> gupy,
        List<String> principais) {

    public Perfil {
        formacao = formacao == null ? List.of() : List.copyOf(formacao);
        experiencias = experiencias == null ? List.of() : List.copyOf(experiencias);
        projetos = projetos == null ? List.of() : List.copyOf(projetos);
        habilidades = habilidades == null ? Map.of() : Map.copyOf(habilidades);
        idiomas = idiomas == null ? List.of() : List.copyOf(idiomas);
        complementares = complementares == null ? List.of() : List.copyOf(complementares);
        respostas = respostas == null ? new Respostas(null, null, null, null, null) : respostas;
        gupy = gupy == null ? List.of() : List.copyOf(gupy);
        principais = principais == null ? List.of() : List.copyOf(principais);
    }

    /** Sem a lista "principais" (o núcleo que vai em todo currículo). */
    public Perfil(Contato contato, String resumo, List<Formacao> formacao, List<Experiencia> experiencias,
            List<Projeto> projetos, Map<String, Nivel> habilidades, List<String> idiomas, List<String> complementares,
            Respostas respostas, List<String> gupy) {
        this(contato, resumo, formacao, experiencias, projetos, habilidades, idiomas, complementares, respostas, gupy,
                null);
    }

    public record Contato(String nome, String cidade, String telefone, String email, String github, String linkedin) {}

    public record Formacao(String instituicao, String curso, String inicio, String fim) {}

    public record Experiencia(String empresa, String cargo, String inicio, String fim, List<String> bullets,
            List<String> tecnologias) {
        public Experiencia {
            bullets = bullets == null ? List.of() : List.copyOf(bullets);
            tecnologias = tecnologias == null ? List.of() : List.copyOf(tecnologias);
        }
    }

    public record Projeto(String nome, String contexto, String descricao, List<String> tecnologias, List<String> links) {
        public Projeto {
            tecnologias = tecnologias == null ? List.of() : List.copyOf(tecnologias);
            links = links == null ? List.of() : List.copyOf(links);
        }
    }

    public record Respostas(String pretensaoSalarial, String disponibilidade, String inicio, String modelos,
            List<String> motivacoes) {
        public Respostas {
            motivacoes = motivacoes == null ? List.of() : List.copyOf(motivacoes);
        }
    }

    /**
     * Nível declarado em "habilidades"; se não estiver lá mas aparecer em projeto ou experiência, conta como USA.
     */
    public Optional<Nivel> nivelDe(String tecnologia) {
        String alvo = tecnologia.toLowerCase(Locale.ROOT);
        for (var e : habilidades.entrySet()) {
            if (e.getKey().toLowerCase(Locale.ROOT).equals(alvo)) {
                return Optional.of(e.getValue());
            }
        }
        boolean usada = projetos.stream().flatMap(p -> p.tecnologias().stream())
                .anyMatch(t -> t.toLowerCase(Locale.ROOT).equals(alvo))
                || experiencias.stream().flatMap(x -> x.tecnologias().stream())
                        .anyMatch(t -> t.toLowerCase(Locale.ROOT).equals(alvo));
        return usada ? Optional.of(Nivel.USA) : Optional.empty();
    }

    /** Das tecnologias pedidas, as que você marcou como "estudo" (a vaga fica em Quase lá por causa delas). */
    public List<String> emEstudo(List<String> tecnologias) {
        return tecnologias.stream().filter(t -> nivelDe(t).orElse(null) == Nivel.ESTUDO).toList();
    }

    /** Todas as tecnologias que o perfil conhece (habilidades + projetos + experiências). */
    public java.util.Set<String> todasTecnologias() {
        var set = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        set.addAll(habilidades.keySet());
        projetos.forEach(p -> set.addAll(p.tecnologias()));
        experiencias.forEach(x -> set.addAll(x.tecnologias()));
        return set;
    }
}
