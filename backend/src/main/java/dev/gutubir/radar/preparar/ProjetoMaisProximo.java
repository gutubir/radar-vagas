package dev.gutubir.radar.preparar;

import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.vaga.Vaga;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Escolhe qual projeto do perfil está mais perto de uma vaga. Vale para o currículo (ordem dos projetos) e para a
 * resposta "conte sobre um projeto do qual você se orgulha", assim os dois falam do mesmo projeto.
 *
 * <p>Pontos: tecnologia obrigatória da vaga vale 2, diferencial vale 1. Pelo título, vaga "full stack" dá 3 pontos
 * ao projeto que tem tecnologia de front e de back; "front-end" e "back-end" dão 2 ao projeto da área. Empate
 * mantém a ordem do perfil.
 */
final class ProjetoMaisProximo {

    private static final Set<String> FRONT = Set.of("react", "javascript", "typescript", "html", "css", "vite",
            "tailwind css", "angular", "vue", "vue.js", "next.js");
    private static final Set<String> BACK = Set.of("java", "spring boot", "python", "fastapi", "node.js", "express",
            "nestjs", "c#", ".net", "php", "laravel", "go", "kotlin", "postgresql", "mysql", "sql", "rest");

    private ProjetoMaisProximo() {
    }

    static int pontos(Perfil.Projeto p, Vaga vaga) {
        Set<String> obrigatorias = minusculas(vaga.obrigatorias());
        Set<String> desejaveis = minusculas(vaga.desejaveis());
        int pontos = 0;
        for (String t : p.tecnologias()) {
            String x = t.toLowerCase(Locale.ROOT);
            pontos += obrigatorias.contains(x) ? 2 : desejaveis.contains(x) ? 1 : 0;
        }
        String titulo = semAcento(vaga.titulo());
        boolean temFront = p.tecnologias().stream().anyMatch(t -> FRONT.contains(t.toLowerCase(Locale.ROOT)));
        boolean temBack = p.tecnologias().stream().anyMatch(t -> BACK.contains(t.toLowerCase(Locale.ROOT)));
        if (titulo.contains("full stack") || titulo.contains("fullstack") || titulo.contains("full-stack")) {
            pontos += temFront && temBack ? 3 : 0;
        } else if (titulo.contains("front")) {
            pontos += temFront ? 2 : 0;
        } else if (titulo.contains("back")) {
            pontos += temBack ? 2 : 0;
        }
        return pontos;
    }

    /** Do mais perto da vaga para o mais longe; quem empata fica na ordem do perfil. */
    static List<Perfil.Projeto> ordenar(List<Perfil.Projeto> projetos, Vaga vaga) {
        return projetos.stream().sorted(Comparator.comparingInt((Perfil.Projeto p) -> -pontos(p, vaga))).toList();
    }

    static Optional<Perfil.Projeto> melhor(List<Perfil.Projeto> projetos, Vaga vaga) {
        return ordenar(projetos, vaga).stream().findFirst();
    }

    private static Set<String> minusculas(List<String> l) {
        return l.stream().map(x -> x.toLowerCase(Locale.ROOT)).collect(java.util.stream.Collectors.toSet());
    }

    private static String semAcento(String s) {
        String t = s == null ? "" : s;
        return java.text.Normalizer.normalize(t, java.text.Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT);
    }
}
