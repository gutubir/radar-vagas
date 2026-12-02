package dev.gutubir.radar.relatorio;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.perfil.Nivel;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.vaga.Faixa;
import dev.gutubir.radar.vaga.Status;
import dev.gutubir.radar.vaga.Trilha;
import dev.gutubir.radar.vaga.Vaga;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class RelatorioSemanalTest {

    Perfil perfil = new Perfil(null, null, null, null, null, Map.of("Java", Nivel.USA, "C#", Nivel.ESTUDO), null,
            null, null, null);

    static Vaga v(String id, List<String> obrig, List<String> desej, Faixa faixa, List<String> faltando, String quando) {
        return new Vaga(id, "gupy", "Dev " + id, "E", "", "", "remoto", "https://x/" + id, "", null,
                Instant.parse(quando), obrig, desej, faixa, faltando, Status.NOVA);
    }

    List<Vaga> vagas = List.of(
            v("1", List.of("Java", "Go"), List.of("AWS"), Faixa.PARCIAL, List.of("Go"), "2026-11-23T10:00:00Z"),
            v("2", List.of("C#", "Go", "AWS"), List.of(), Faixa.FORA, List.of("Go", "AWS"), "2026-11-24T10:00:00Z"),
            v("3", List.of("Go", "Rust", "Kafka"), List.of("Docker"), Faixa.FORA, List.of("Go", "Rust", "Kafka"),
                    "2026-11-25T10:00:00Z"),
            v("4", List.of("Java"), List.of(), Faixa.COMBINA, List.of(), "2026-11-26T10:00:00Z"),
            v("antiga", List.of("PHP"), List.of(), Faixa.FORA, List.of("PHP"), "2026-11-10T10:00:00Z"));

    @Test
    void rankingETop3QueFaltam() {
        Relatorio r = RelatorioSemanal.gerar(LocalDate.parse("2026-11-23"), vagas, perfil);

        assertThat(r.totalVagas()).isEqualTo(4);
        assertThat(r.ranking().get(0).tecnologia()).isEqualTo("Go");
        assertThat(r.ranking().get(0).vagas()).isEqualTo(3);
        assertThat(r.topFaltando()).extracting(ContagemTech::tecnologia).containsExactly("Go", "AWS", "Kafka"); // empate em 1 vaga: desempata por quantas liberaria, depois nome
        assertThat(r.topFaltando().get(0).liberaria()).isEqualTo(3);
        assertThat(r.topFaltando()).noneMatch(c -> c.tecnologia().equals("C#")); // em estudo não é "falta"
        assertThat(r.sugestoesProjeto()).containsKeys("Go", "AWS", "Kafka");
        assertThat(r.porFaixa()).containsEntry("FORA", 2L).containsEntry("COMBINA", 1L);
    }

    @Test
    void relatorioFicaSeparadoPorTrilha() {
        List<Vaga> todas = new java.util.ArrayList<>(vagas);
        todas.add(new Vaga("d1", "gupy", "DevOps Júnior", "E", "", "", "remoto", "https://x/d1", "", null,
                Instant.parse("2026-11-24T10:00:00Z"), List.of("AWS", "Docker"), List.of(), Faixa.PARCIAL,
                List.of("AWS"), Status.NOVA));

        Relatorio dev = RelatorioSemanal.gerar(LocalDate.parse("2026-11-23"), todas, perfil);
        Relatorio devops = RelatorioSemanal.gerar(LocalDate.parse("2026-11-23"), todas, perfil,
                Trilha.DEVOPS);

        assertThat(dev.totalVagas()).isEqualTo(4);
        assertThat(devops.totalVagas()).isEqualTo(1);
        assertThat(devops.ranking()).extracting(ContagemTech::tecnologia).containsExactlyInAnyOrder("AWS", "Docker");
        // o perfil de teste não tem AWS nem Docker, e nenhuma tecnologia de dev (Java, Go...) entra aqui
        assertThat(devops.topFaltando()).extracting(ContagemTech::tecnologia).containsExactlyInAnyOrder("AWS", "Docker");
    }

    @Test
    void evolucaoTemUmaLinhaPorSemana() {
        Relatorio r = RelatorioSemanal.gerar(LocalDate.parse("2026-11-23"), vagas, perfil);
        assertThat(r.evolucao()).hasSize(8);
        assertThat(r.evolucao().get(7).semana()).isEqualTo(LocalDate.parse("2026-11-23"));
        assertThat(r.evolucao().get(7).total()).isEqualTo(4);
        assertThat(r.evolucao().get(5).total()).isEqualTo(1);
    }
}
