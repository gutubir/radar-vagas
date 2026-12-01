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
    void mesmaVagaEmOutroSiteNaoDuplicaEGuardaOLink() {
        Vaga gupy = Vaga.nova("gupy", "Desenvolvedor Python Júnior", "BairesDev", "", "", "remoto",
                "https://bairesdev.gupy.io/jobs/1", "x", null);
        Vaga linkedin = Vaga.nova("linkedin", "Desenvolvedor Python Junior - Trabalho Remoto", "BairesDev LTDA", "", "",
                "remoto", "https://www.linkedin.com/jobs/view/99", "x", null);
        assertThat(repo.salvarSeNova(gupy)).isTrue();
        assertThat(repo.salvarSeNova(linkedin)).isFalse();
        assertThat(repo.listar()).hasSize(1);
        assertThat(repo.outrosSites().get(gupy.id()))
                .containsExactly(new VagaRepository.OutroSite("linkedin", "https://www.linkedin.com/jobs/view/99"));
        // outra vaga da mesma empresa continua separada
        assertThat(repo.salvarSeNova(Vaga.nova("gupy", "Desenvolvedor Java Júnior", "BairesDev", "", "", "remoto",
                "https://bairesdev.gupy.io/jobs/2", "x", null))).isTrue();
    }

    @Test
    void repetidasAntigasSaoJuntadasMantendoAQueVoceMexeu() throws Exception {
        var ds = new DriverManagerDataSource("jdbc:sqlite:" + tmp.resolve("velho.db"));
        var jdbc = org.springframework.jdbc.core.simple.JdbcClient.create(ds);
        new VagaRepository(ds); // cria a tabela
        jdbc.sql("UPDATE vaga SET chave=NULL").update();
        // simula banco antigo: duas cópias gravadas sem chave
        for (String[] r : new String[][] {{"a", "NOVA", "1"}, {"b", "CANDIDATADO", "2"}, {"c", "NOVA", "3"}}) {
            jdbc.sql("""
                    INSERT INTO vaga (id, fonte, titulo, empresa, url, coletada_em, status)
                    VALUES (?, 'remotar', 'Dev Jr Java', 'ACME', ?, ?, ?)""")
                    .params(r[0], "https://x/" + r[0], Long.parseLong(r[2]), r[1]).update();
        }
        VagaRepository reaberto = new VagaRepository(ds);
        assertThat(reaberto.listar()).extracting(Vaga::id).containsExactly("b");
        assertThat(reaberto.outrosSites().get("b")).hasSize(2);
    }

    @Test
    void etapasGuardamAData() {
        Vaga v = vaga("https://x.gupy.io/job/9");
        repo.salvarSeNova(v);
        String antes = repo.versao();
        repo.registrarEtapa(v.id(), Status.CANDIDATADO, Instant.parse("2026-11-20T10:00:00Z"));
        repo.registrarEtapa(v.id(), Status.ENTREVISTA, Instant.parse("2026-11-25T10:00:00Z"));
        assertThat(repo.etapas(v.id())).extracting(VagaRepository.Etapa::status)
                .containsExactly(Status.CANDIDATADO, Status.ENTREVISTA);
        assertThat(repo.ultimaMudancaDeEtapa().get(v.id())).isEqualTo(Instant.parse("2026-11-25T10:00:00Z"));
        assertThat(repo.versao()).isNotEqualTo(antes);
    }

    @Test
    void chaveIgnoraEnfeitesEOrdem() {
        assertThat(ChaveVaga.de("BairesDev", "Desenvolvedor Python Junior - Trabalho Remoto | REF#367842"))
                .isEqualTo(ChaveVaga.de("BairesDev", "Python Developer Júnior (Remoto)"));
        assertThat(ChaveVaga.de("ACME", "Dev Fullstack Jr")).isEqualTo(ChaveVaga.de("ACME", "Desenvolvedor Full Stack Júnior"));
        assertThat(ChaveVaga.de("ACME", "Dev Java Jr")).isNotEqualTo(ChaveVaga.de("ACME", "Dev Python Jr"));
        assertThat(ChaveVaga.de("", "Dev Java Jr")).isNull();
    }

    @Test
    void mesmaVagaDaGupyEmLinksDiferentesTemMesmoId() {
        String doPortal = "https://vemprabip.gupy.io/job/eyJqb2JJZCI6MTI4NDQ4NDksInNvdXJjZSI6Imd1cHlfcG9ydGFsIn0=?jobBoardSource=gupy_portal";
        String daEmpresa = "https://vemprabip.gupy.io/jobs/12844849?jobBoardSource=gupy_portal";
        assertThat(Vaga.idPara("gupy", doPortal)).isEqualTo(Vaga.idPara("gupy", daEmpresa));
        // o Remotar também divulga vagas da Gupy: a mesma vaga não pode aparecer duas vezes
        assertThat(Vaga.idPara("remotar", daEmpresa)).isEqualTo(Vaga.idPara("gupy", daEmpresa));
    }

    @Test
    void vagasDoIndeedComCodigosDiferentesTemIdsDiferentes() {
        // no Indeed o código da vaga fica no ?jk=: sem ele, todas viravam a mesma vaga
        String a = Vaga.idPara("telegram", "https://br.indeed.com/viewjob?jk=dabd8b0ca874daa1");
        String b = Vaga.idPara("telegram", "https://br.indeed.com/viewjob?jk=05ae4561917d9072");
        assertThat(a).isNotEqualTo(b);
        // o resto da query (origem do clique) não muda a vaga
        assertThat(Vaga.idPara("telegram", "https://br.indeed.com/viewjob?from=share&jk=dabd8b0ca874daa1&utm=x"))
                .isEqualTo(a);
    }
}
