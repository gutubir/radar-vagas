package dev.gutubir.radar.preparar;

import java.util.List;

public record Resposta(String pergunta, String texto, List<String> avisos) {

    public Resposta {
        avisos = avisos == null ? List.of() : List.copyOf(avisos);
    }
}
