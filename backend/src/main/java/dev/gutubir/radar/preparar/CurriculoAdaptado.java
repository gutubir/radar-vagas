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

    /**
     * Um item de "Habilidades técnicas". {@code grupo} é o tipo (LINGUAGEM, BACKEND...: veja SelecaoHabilidades) e
     * {@code pedida} diz se a vaga pede essa tecnologia.
     */
    public record Habilidade(String nome, Nivel nivel, String grupo, boolean pedida) {

        /** Título do grupo no currículo ("Linguagens", "Banco de dados"...). */
        public String tituloGrupo() {
            try {
                return SelecaoHabilidades.Tipo.valueOf(grupo).titulo;
            } catch (IllegalArgumentException | NullPointerException e) {
                return "Outras";
            }
        }
    }
}
