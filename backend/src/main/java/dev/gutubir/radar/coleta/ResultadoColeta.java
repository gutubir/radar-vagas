package dev.gutubir.radar.coleta;

import java.time.Instant;
import java.util.Map;

/**
 * {@code erros}: fonte -> mensagem, para a tela mostrar "Gupy ✓ Indeed ✗".
 * {@code combinam}: das novas, quantas combinam com o perfil (para a notificação).
 */
public record ResultadoColeta(Instant quando, int novas, int combinam, Map<String, Integer> encontradasPorFonte,
        Map<String, String> erros) {}
