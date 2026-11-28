package dev.gutubir.radar.perfil;

import java.nio.file.Path;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.dataformat.yaml.YAMLMapper;

public final class PerfilLoader {

    private static final YAMLMapper YAML = YAMLMapper.builder()
            .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private PerfilLoader() {}

    public static Perfil carregar(Path arquivo) {
        return YAML.readValue(arquivo.toFile(), Perfil.class);
    }

    /** O perfil em YAML, para mandar como contexto para a IA. */
    public static String paraYaml(Perfil perfil) {
        return YAML.writeValueAsString(perfil);
    }
}
