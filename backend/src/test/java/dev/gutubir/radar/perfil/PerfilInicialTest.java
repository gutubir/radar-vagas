package dev.gutubir.radar.perfil;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PerfilInicialTest {

    @TempDir
    Path home;

    @Test
    void semPerfilCopiaOExemplo() throws Exception {
        Files.writeString(home.resolve("perfil.exemplo.yaml"), "contato:\n  nome: Fulana\n");
        PerfilService.criarSeFaltar(home);
        assertThat(home.resolve("perfil.yaml")).hasContent("contato:\n  nome: Fulana\n");
    }

    @Test
    void nuncaSobrescreveOSeuPerfil() throws Exception {
        Files.writeString(home.resolve("perfil.exemplo.yaml"), "contato:\n  nome: Fulana\n");
        Files.writeString(home.resolve("perfil.yaml"), "contato:\n  nome: Rafael\n");
        PerfilService.criarSeFaltar(home);
        assertThat(home.resolve("perfil.yaml")).hasContent("contato:\n  nome: Rafael\n");
    }
}
