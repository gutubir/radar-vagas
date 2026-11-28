package dev.gutubir.radar.tech;

import java.util.List;

public record Requisitos(List<String> obrigatorias, List<String> desejaveis) {

    public Requisitos {
        obrigatorias = obrigatorias == null ? List.of() : List.copyOf(obrigatorias);
        desejaveis = desejaveis == null ? List.of() : List.copyOf(desejaveis);
    }
}
