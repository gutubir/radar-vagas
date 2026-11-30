package dev.gutubir.radar.coleta;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.coleta.VagasEncerradas.Resposta;
import dev.gutubir.radar.coleta.VagasEncerradas.Situacao;
import dev.gutubir.radar.vaga.Etapas;
import dev.gutubir.radar.vaga.Status;
import dev.gutubir.radar.vaga.Vaga;
import dev.gutubir.radar.vaga.VagaRepository;
import java.net.URI;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class VagasEncerradasTest {

    @TempDir
    Path tmp;

    VagaRepository repo;
    Map<String, Resposta> respostas = new HashMap<>();
    List<String> pedidos = new ArrayList<>();
    VagasEncerradas conferencia;

    @BeforeEach
    void setUp() {
        repo = new VagaRepository(new DriverManagerDataSource("jdbc:sqlite:" + tmp.resolve("t.db")));
        conferencia = new VagasEncerradas(repo, new Etapas(repo, e -> {}), (URI u, Map<String, String> c) -> {
            pedidos.add(u + (c.isEmpty() ? "" : " " + c));
            return respostas.getOrDefault(u.toString(), new Resposta(500, "", null));
        }, 0);
    }

    static String gupy(String status, String expira) {
        return "<html><script id=\"__NEXT_DATA__\" type=\"application/json\">{\"props\":{\"pageProps\":{\"job\":"
                + "{\"status\":\"" + status + "\",\"expiresAt\":\"" + expira + "\"}}}}</script></html>";
    }

    @Test
    void gupyPeloStatusPelaDataEPeloLogin() {
        String amanha = LocalDate.now().plusDays(1).toString();
        assertThat(VagasEncerradas.gupy(new Resposta(200, gupy("published", amanha), null))).isEqualTo(Situacao.ABERTA);
        assertThat(VagasEncerradas.gupy(new Resposta(200, gupy("closed", amanha), null))).isEqualTo(Situacao.ENCERRADA);
        assertThat(VagasEncerradas.gupy(new Resposta(200, gupy("published", "2020-01-01"), null)))
                .isEqualTo(Situacao.ENCERRADA);
        assertThat(VagasEncerradas.gupy(new Resposta(307, "", "https://x.gupy.io/candidates/signin")))
                .isEqualTo(Situacao.ENCERRADA);
        assertThat(VagasEncerradas.gupy(new Resposta(503, "", null))).isEqualTo(Situacao.NAO_SEI);
    }

    @Test
    void cadaSiteNoSeuJeito() throws Exception {
        respostas.put("https://acme.gupy.io/jobs/12844849", new Resposta(307, "", "/candidates/signin"));
        respostas.put("https://api.inhire.app/job-posts/public/pages/4edc9a91-76a5-4278-b8da-3fe6ea5ac258",
                new Resposta(200, "{\"status\":\"published\"}", null));
        respostas.put("https://trampos.co/api/v2/opportunities/775253",
                new Resposta(200, "{\"status\":\"not_found\"}", null));
        respostas.put("https://api.github.com/repos/backend-br/vagas/issues/1",
                new Resposta(200, "{\"state\":\"closed\"}", null));
        respostas.put("https://api.lever.co/v0/postings/neon/0c1f9f2e-7a0e-4b38-9b8a-2a1a1d1c1b1a",
                new Resposta(404, "", null));

        assertThat(conferencia.situacao(
                "https://acme.gupy.io/job/eyJqb2JJZCI6MTI4NDQ4NDksInNvdXJjZSI6Imd1cHlfcG9ydGFsIn0=?x=1"))
                .isEqualTo(Situacao.ENCERRADA);
        assertThat(conferencia.situacao("https://db1.inhire.app/vagas/4edc9a91-76a5-4278-b8da-3fe6ea5ac258/dev"))
                .isEqualTo(Situacao.ABERTA);
        assertThat(pedidos).anyMatch(p -> p.contains("X-Tenant=db1"));
        assertThat(conferencia.situacao("https://trampos.co/oportunidades/775253")).isEqualTo(Situacao.ENCERRADA);
        assertThat(conferencia.situacao("https://github.com/backend-br/vagas/issues/1")).isEqualTo(Situacao.ENCERRADA);
        assertThat(conferencia.situacao("https://jobs.lever.co/neon/0c1f9f2e-7a0e-4b38-9b8a-2a1a1d1c1b1a"))
                .isEqualTo(Situacao.ENCERRADA);
        // sem jeito confiável de saber: não mexe
        pedidos.clear();
        assertThat(conferencia.situacao("https://www.linkedin.com/jobs/view/123")).isEqualTo(Situacao.NAO_SEI);
        assertThat(pedidos).isEmpty();
    }

    @Test
    void marcaEncerradaSoAsQueSairamDoArENaoConfereDeNovoLogo() {
        Vaga aberta = Vaga.nova("github", "Dev Jr", "A", "", "", "remoto",
                "https://github.com/backend-br/vagas/issues/2", "", null);
        Vaga fechada = Vaga.nova("github", "Dev Pleno", "B", "", "", "remoto",
                "https://github.com/backend-br/vagas/issues/1", "", null);
        Vaga candidatada = Vaga.nova("github", "Dev Sr", "C", "", "", "remoto",
                "https://github.com/backend-br/vagas/issues/3", "", null).comStatus(Status.CANDIDATADO);
        List.of(aberta, fechada, candidatada).forEach(repo::salvarSeNova);
        respostas.put("https://api.github.com/repos/backend-br/vagas/issues/1",
                new Resposta(200, "{\"state\":\"closed\"}", null));
        respostas.put("https://api.github.com/repos/backend-br/vagas/issues/2",
                new Resposta(200, "{\"state\":\"open\"}", null));
        respostas.put("https://api.github.com/repos/backend-br/vagas/issues/3",
                new Resposta(200, "{\"state\":\"closed\"}", null));

        assertThat(conferencia.conferir()).isEqualTo(1);

        assertThat(repo.buscar(fechada.id()).orElseThrow().status()).isEqualTo(Status.ENCERRADA);
        assertThat(repo.etapas(fechada.id())).extracting(VagaRepository.Etapa::status)
                .containsExactly(Status.ENCERRADA);
        assertThat(repo.buscar(aberta.id()).orElseThrow().status()).isEqualTo(Status.NOVA);
        assertThat(repo.buscar(candidatada.id()).orElseThrow().status()).isEqualTo(Status.CANDIDATADO);
        pedidos.clear();
        assertThat(conferencia.conferir()).isZero();
        assertThat(pedidos).isEmpty();
    }
}
