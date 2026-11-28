package dev.gutubir.radar.perfil;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.tech.DicionarioTech;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PerfilServiceTest {

    @TempDir
    Path tmp;

    @Test
    void apelidosNoPerfilViramNomeCanonico() throws Exception {
        Path yaml = tmp.resolve("perfil.yaml");
        Files.writeString(yaml, """
                habilidades:
                  Spring: usa
                  Postgres: basico
                  Linguagem Inventada: usa
                projetos:
                  - nome: X
                    tecnologias: [Node, JS]
                """);
        PerfilService s = new PerfilService(yaml, new DicionarioTech());
        Perfil p = s.atual();
        assertThat(p.nivelDe("Spring Boot")).contains(Nivel.USA);
        assertThat(p.nivelDe("PostgreSQL")).contains(Nivel.BASICO);
        assertThat(p.nivelDe("Node.js")).contains(Nivel.USA);
        assertThat(p.nivelDe("JavaScript")).contains(Nivel.USA);
        assertThat(s.nomesDesconhecidos()).containsExactly("Linguagem Inventada");
    }
}
