package dev.gutubir.radar.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.vaga.Status;
import dev.gutubir.radar.vaga.Vaga;
import dev.gutubir.radar.vaga.VagaRepository;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class LembretesTest {

    @TempDir
    Path home;

    VagaRepository repo;
    Lembretes lembretes;
    Instant agora = Instant.parse("2026-11-30T13:00:00Z");

    @BeforeEach
    void setUp() {
        repo = new VagaRepository(new DriverManagerDataSource("jdbc:sqlite:" + home.resolve("t.db")));
        lembretes = new Lembretes(repo, new TelegramApi(home.toString(), (u, j) -> "{}", (u, c, a, l) -> "{}"));
    }

    Vaga candidatada(String url, Status status, Duration ha) {
        Vaga v = Vaga.nova("gupy", "Dev Java Jr", "ACME", "", "", "remoto", url, "", null).comStatus(status);
        repo.salvarSeNova(v);
        repo.registrarEtapa(v.id(), status, agora.minus(ha));
        return v;
    }

    @Test
    void lembraDepoisDeUmaSemanaNaMesmaEtapa() {
        Vaga velha = candidatada("https://a.gupy.io/jobs/1", Status.CANDIDATADO, Duration.ofDays(8));
        candidatada("https://a.gupy.io/jobs/2", Status.CANDIDATADO, Duration.ofDays(3));
        candidatada("https://a.gupy.io/jobs/3", Status.RECUSADO, Duration.ofDays(30));
        assertThat(lembretes.pendentes(agora)).extracting(Vaga::id).containsExactly(velha.id());
    }

    @Test
    void repeteSoDepoisDeOutraSemanaEParaNoTerceiroOuAoSilenciar() {
        Vaga v = candidatada("https://a.gupy.io/jobs/1", Status.CANDIDATADO, Duration.ofDays(30));
        repo.registrarLembrete(v.id(), Lembretes.RETORNO, agora.minus(Duration.ofDays(2)));
        assertThat(lembretes.pendentes(agora)).isEmpty();

        repo.registrarLembrete(v.id(), Lembretes.RETORNO, agora.minus(Duration.ofDays(20)));
        repo.registrarLembrete(v.id(), Lembretes.RETORNO, agora.minus(Duration.ofDays(15)));
        assertThat(lembretes.pendentes(agora.plus(Duration.ofDays(10)))).isEmpty(); // já foram 3

        Vaga outra = candidatada("https://a.gupy.io/jobs/2", Status.TESTE, Duration.ofDays(9));
        repo.registrarLembrete(outra.id(), Lembretes.SILENCIAR, agora.minus(Duration.ofDays(1)));
        assertThat(lembretes.pendentes(agora.plus(Duration.ofDays(10)))).isEmpty();
    }

    @Test
    void mudarDeEtapaComecaAContarDeNovo() {
        Vaga v = candidatada("https://a.gupy.io/jobs/1", Status.CANDIDATADO, Duration.ofDays(30));
        repo.registrarLembrete(v.id(), Lembretes.SILENCIAR, agora.minus(Duration.ofDays(20)));
        repo.atualizar(v.comStatus(Status.ENTREVISTA));
        repo.registrarEtapa(v.id(), Status.ENTREVISTA, agora.minus(Duration.ofDays(7)));
        assertThat(lembretes.pendentes(agora)).hasSize(1);
        assertThat(Lembretes.texto(v.comStatus(Status.ENTREVISTA), 7)).contains("7 dias da etapa de entrevista");
        assertThat(Lembretes.botoes(v.comStatus(Status.ENTREVISTA)).toString()).contains("o:" + v.id(), "r:", "s:");
    }
}
