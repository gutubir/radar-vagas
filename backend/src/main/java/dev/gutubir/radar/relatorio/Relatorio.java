package dev.gutubir.radar.relatorio;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public record Relatorio(
        LocalDate semana,
        int totalVagas,
        Map<String, Long> porFaixa,
        List<ContagemTech> ranking,
        List<ContagemTech> topFaltando,
        Map<String, String> sugestoesProjeto,
        List<SemanaResumo> evolucao) {

    public record SemanaResumo(LocalDate semana, int total, long combina, long parcial, long fora) {}
}
