package dev.gutubir.radar.perfil;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class PerfilLoaderTest {

    Perfil perfil = PerfilLoader.carregar(Path.of("src/test/resources/perfil-exemplo.yaml"));

    @Test
    void carregaNiveis() {
        assertThat(perfil.nivelDe("Java")).contains(Nivel.USA);
        assertThat(perfil.nivelDe("java")).contains(Nivel.USA);
        assertThat(perfil.nivelDe("Docker")).contains(Nivel.BASICO);
        assertThat(perfil.nivelDe("C#")).contains(Nivel.ESTUDO);
        assertThat(perfil.nivelDe("Rust")).isEmpty();
    }

    @Test
    void tecnologiasDeProjetosEExperienciasContamComoUsa() {
        assertThat(perfil.nivelDe("Spring Boot")).contains(Nivel.USA);
        assertThat(perfil.nivelDe("SQL")).contains(Nivel.USA);
    }

    @Test
    void respostasAusentesViramNull() {
        assertThat(perfil.respostas().disponibilidade()).isEqualTo("Integral");
        assertThat(perfil.respostas().pretensaoSalarial()).isNull();
        assertThat(perfil.contato().nome()).isEqualTo("Fulano de Tal");
        assertThat(perfil.experiencias().get(0).fim()).isEqualTo("atual");
    }

    @Test
    void perfilDeExemploDoProjetoCarrega() {
        // é o que quem baixa o projeto recebe (o perfil.yaml de verdade fica fora do Git)
        Perfil exemplo = PerfilLoader.carregar(Path.of("../perfil.exemplo.yaml"));
        assertThat(exemplo.contato().nome()).isEqualTo("Fulana de Tal");
        assertThat(exemplo.nivelDe("Java")).contains(Nivel.USA);
        assertThat(exemplo.gupy()).contains("Spring Boot");
    }

    @Test
    void seuPerfilCarregaSeExistir() {
        Path seu = Path.of("../perfil.yaml");
        org.junit.jupiter.api.Assumptions.assumeTrue(java.nio.file.Files.exists(seu), "sem perfil.yaml local");
        assertThat(PerfilLoader.carregar(seu).contato()).isNotNull();
    }
}
