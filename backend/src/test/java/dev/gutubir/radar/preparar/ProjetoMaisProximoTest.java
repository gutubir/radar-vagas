package dev.gutubir.radar.preparar;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.vaga.Vaga;
import java.util.List;
import org.junit.jupiter.api.Test;

class ProjetoMaisProximoTest {

    Perfil.Projeto python = projeto("Gravador", "Python", "FastAPI");
    Perfil.Projeto backend = projeto("Estoque", "Java", "Spring Boot", "PostgreSQL", "Docker");
    Perfil.Projeto front = projeto("Cardápio", "React", "JavaScript", "CSS");
    Perfil.Projeto fullStack = projeto("Loja", "Java", "React", "PostgreSQL");
    List<Perfil.Projeto> todos = List.of(python, backend, front, fullStack);

    static Perfil.Projeto projeto(String nome, String... techs) {
        return new Perfil.Projeto(nome, "", "Descrição de " + nome, List.of(techs), List.of());
    }

    static Vaga vaga(String titulo, List<String> obrigatorias, List<String> desejaveis) {
        return Vaga.nova("gupy", titulo, "ACME", "", "", "remoto", "https://acme.gupy.io/job/1", "", null)
                .comClassificacao(obrigatorias, desejaveis, null, List.of());
    }

    @Test
    void oProjetoQueMaisTemOQueAVagaPedeVaiPrimeiro() {
        Vaga v = vaga("Desenvolvedor Java Júnior", List.of("Java", "Spring Boot"), List.of());
        assertThat(ProjetoMaisProximo.ordenar(todos, v)).first().isEqualTo(backend);
    }

    @Test
    void osDiferenciaisDesempatam() {
        Vaga v = vaga("Desenvolvedor Júnior", List.of("Java"), List.of("Docker"));
        assertThat(ProjetoMaisProximo.ordenar(todos, v)).first().isEqualTo(backend);
    }

    @Test
    void vagaFullStackPrefereProjetoComFrontEBack() {
        Vaga v = vaga("Desenvolvedor Full Stack Júnior", List.of(), List.of());
        assertThat(ProjetoMaisProximo.melhor(todos, v)).contains(fullStack);
    }

    @Test
    void vagaDeFrontPrefereProjetoDeFront() {
        Vaga v = vaga("Desenvolvedor Front-end Júnior", List.of(), List.of());
        assertThat(ProjetoMaisProximo.melhor(todos, v)).contains(front);
    }

    @Test
    void vagaDeBackPrefereProjetoDeBack() {
        Vaga v = vaga("Desenvolvedor Backend Júnior", List.of(), List.of());
        assertThat(ProjetoMaisProximo.melhor(todos, v)).contains(python);
    }

    @Test
    void semNadaEmComumMantemAOrdemDoPerfil() {
        Vaga v = vaga("Analista de Qualidade", List.of("Selenium"), List.of());
        assertThat(ProjetoMaisProximo.ordenar(todos, v)).containsExactlyElementsOf(todos);
    }

    @Test
    void semProjetosNaoTemMelhor() {
        assertThat(ProjetoMaisProximo.melhor(List.of(), vaga("Dev", List.of(), List.of()))).isEmpty();
    }
}
