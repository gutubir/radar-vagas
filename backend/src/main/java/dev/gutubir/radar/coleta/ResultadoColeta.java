package dev.gutubir.radar.coleta;

import java.time.Instant;
import java.util.Map;

/** {@code erros}: fonte -> mensagem, para a tela mostrar "Gupy ✓ Indeed ✗". */
public record ResultadoColeta(Instant quando, int novas, Map<String, Integer> encontradasPorFonte,
        Map<String, String> erros) {}
