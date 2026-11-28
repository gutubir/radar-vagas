package dev.gutubir.radar.preparar;

import dev.gutubir.radar.perfil.Nivel;
import dev.gutubir.radar.perfil.Perfil;
import java.util.List;

/** O currículo de uma vaga: mesmo conteúdo do perfil, reordenado e (com IA) reescrito. */
public record CurriculoAdaptado(
        Perfil.Contato contato,
        String resumo,
        List<Habilidade> habilidades,
        List<Perfil.Experiencia> experiencias,
        List<Perfil.Projeto> projetos,
        List<Perfil.Formacao> formacao,
        List<String> idiomas,
        List<String> complementares,
        List<String> avisos,
        boolean usouIa) {

    public record Habilidade(String nome, Nivel nivel) {}
}
