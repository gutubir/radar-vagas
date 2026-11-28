package dev.gutubir.radar.vaga;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class VagaRepositoryTest {

    @TempDir
    Path tmp;

    VagaRepository repo;

    @BeforeEach
    void setUp() {
        var ds = new DriverManagerDataSource("jdbc:sqlite:" + tmp.resolve("t.db"));
        repo = new VagaRepository(ds);
    }

    static Vaga vaga(String url) {
        return Vaga.nova("gupy", "Dev Jr Java", "Empresa X", "Palhoça", "SC", "hibrido", url, "Requisitos: Java",
                Instant.parse("2026-11-20T10:00:00Z"));
    }

    @Test
    void mesmaVagaComQueryDiferenteEhSalvaUmaVez() {
        assertThat(repo.salvarSeNova(vaga("https://x.gupy.io/job/abc?jobBoardSource=gupy_portal"))).isTrue();
        assertThat(repo.salvarSeNova(vaga("https://x.gupy.io/job/abc?utm=1"))).isFalse();
        assertThat(repo.listar()).hasSize(1);
    }

    @Test
    void atualizarPersisteStatusEFaixa() {
        Vaga v = vaga("https://x.gupy.io/job/1");
        repo.salvarSeNova(v);
        repo.atualizar(v.comClassificacao(List.of("Java"), List.of("Docker"), Faixa.PARCIAL, List.of("Kotlin"))
                .comStatus(Status.CANDIDATADO));

        Vaga lida = repo.buscar(v.id()).orElseThrow();
        assertThat(lida.status()).isEqualTo(Status.CANDIDATADO);
        assertThat(lida.faixa()).isEqualTo(Faixa.PARCIAL);
        assertThat(lida.obrigatorias()).containsExactly("Java");
        assertThat(lida.desejaveis()).containsExactly("Docker");
        assertThat(lida.faltando()).containsExactly("Kotlin");
        assertThat(lida.publicadaEm()).isEqualTo(Instant.parse("2026-11-20T10:00:00Z"));
    }

    @Test
    void coletadasEntreFiltraPorData() {
        repo.salvarSeNova(vaga("https://x.gupy.io/job/2"));
        assertThat(repo.coletadasEntre(Instant.now().minusSeconds(60), Instant.now().plusSeconds(60))).hasSize(1);
        assertThat(repo.coletadasEntre(Instant.parse("2020-01-01T00:00:00Z"), Instant.parse("2020-01-02T00:00:00Z")))
                .isEmpty();
    }

    @Test
    void mesmaVagaDaGupyEmLinksDiferentesTemMesmoId() {
        String doPortal = "https://vemprabip.gupy.io/job/eyJqb2JJZCI6MTI4NDQ4NDksInNvdXJjZSI6Imd1cHlfcG9ydGFsIn0=?jobBoardSource=gupy_portal";
        String daEmpresa = "https://vemprabip.gupy.io/jobs/12844849?jobBoardSource=gupy_portal";
        assertThat(Vaga.idPara("gupy", doPortal)).isEqualTo(Vaga.idPara("gupy", daEmpresa));
        // o Remotar também divulga vagas da Gupy: a mesma vaga não pode aparecer duas vezes
        assertThat(Vaga.idPara("remotar", daEmpresa)).isEqualTo(Vaga.idPara("gupy", daEmpresa));
    }
}
