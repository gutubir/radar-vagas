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
    void perfilRealDoRafaelCarrega() {
        Perfil real = PerfilLoader.carregar(Path.of("../perfil.yaml"));
        assertThat(real.experiencias().get(0).empresa()).isEqualTo("Deltacom");
        assertThat(real.nivelDe("Python")).contains(Nivel.USA);
    }
}
