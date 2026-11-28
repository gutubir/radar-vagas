package dev.gutubir.radar.perfil;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import java.text.Normalizer;

/** Quanto o Rafael domina uma tecnologia. Só USA e BASICO contam como "tem" por inteiro. */
public enum Nivel {
    USA("usa"), BASICO("basico"), ESTUDO("estudo");

    private final String yaml;

    Nivel(String yaml) {
        this.yaml = yaml;
    }

    @JsonValue
    public String yaml() {
        return yaml;
    }

    @JsonCreator
    public static Nivel de(String texto) {
        String t = Normalizer.normalize(texto.trim().toLowerCase(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return switch (t) {
            case "usa", "uso" -> USA;
            case "basico" -> BASICO;
            case "estudo", "em estudo", "estudando" -> ESTUDO;
            default -> throw new IllegalArgumentException("Nível desconhecido: " + texto + " (use usa, basico ou estudo)");
        };
    }
}
