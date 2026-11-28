package dev.gutubir.radar.coleta;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.vaga.Vaga;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class JSearchFonteTest {

    @TempDir
    Path home;

    @Test
    void converteVagasDoGoogleComOSiteDeOrigem() throws Exception {
        List<Vaga> vagas = JSearchFonte.converter(Files.readString(Path.of("src/test/resources/jsearch.json")));

        assertThat(vagas).hasSize(2); // a 3ª não tem link nem data
        Vaga linkedin = vagas.get(0);
        assertThat(linkedin.fonte()).isEqualTo("linkedin");
        assertThat(linkedin.titulo()).isEqualTo("Desenvolvedor Java Júnior");
        assertThat(linkedin.empresa()).isEqualTo("Empresa Exemplo");
        assertThat(linkedin.modelo()).isEqualTo("remoto");
        assertThat(linkedin.url()).isEqualTo("https://www.linkedin.com/jobs/view/4100000001");
        assertThat(linkedin.publicadaEm()).isNotNull();
        assertThat(linkedin.descricao()).contains("- Java").contains("Salário: R$ 3.500 a R$ 4.500");

        Vaga indeed = vagas.get(1);
        assertThat(indeed.fonte()).isEqualTo("indeed");
        assertThat(indeed.modelo()).isEqualTo("hibrido");
        assertThat(indeed.cidade()).isEqualTo("Florianópolis");
        assertThat(indeed.uf()).isEqualTo("SC");
        // a API v2 manda a data como texto ("há 3 dias")
        assertThat(indeed.publicadaEm()).isBetween(java.time.Instant.now().minus(java.time.Duration.ofDays(4)),
                java.time.Instant.now().minus(java.time.Duration.ofDays(2)));
    }

    @Test
    void vagaSemDataNaoEntra() {
        // o Google omite a data de anúncios velhos (apareceu vaga de 2023 assim)
        String json = """
                {"data":{"jobs":[{"job_title":"Desenvolvedor BackEnd Java Jr","employer_name":"E",
                  "job_publisher":"Indeed","job_apply_link":"https://br.indeed.com/viewjob?jk=1",
                  "job_description":"Java","job_is_remote":true,"job_posted_at":null,
                  "job_posted_at_datetime_utc":null}]}}
                """;
        assertThat(JSearchFonte.converter(json)).isEmpty();
    }

    @Test
    void urlDeBuscaNoBrasilDaUltimaSemana() {
        assertThat(JSearchFonte.urlBusca("desenvolvedor júnior remoto").toString())
                .startsWith("https://jsearch.p.rapidapi.com/search-v2?query=desenvolvedor%20j")
                .contains("&country=br").contains("&date_posted=week").contains("&num_pages=1")
                .doesNotContain("page=1&");
    }

    @Test
    void semChaveNaoBusca() {
        JSearchFonte f = new JSearchFonte(home.toString(), null);
        assertThat(f.ativa(LocalDate.of(2026, 11, 28))).isFalse();
    }

    @Test
    void buscaUmaVezPorDiaEParaAntesDoLimiteDoPlanoGratis() {
        LocalDate hoje = LocalDate.of(2026, 11, 28);
        JSearchFonte f = new JSearchFonte(home.toString(), "chave-teste");
        assertThat(f.ativa(hoje)).isTrue();

        f.registrar(hoje, JSearchFonte.TERMOS.size());
        assertThat(f.ativa(hoje)).as("já buscou hoje").isFalse();
        assertThat(f.ativa(hoje.plusDays(1))).isTrue();

        // o uso fica gravado em dados/: outro objeto (app reiniciado) vê o mesmo uso
        JSearchFonte depois = new JSearchFonte(home.toString(), "chave-teste");
        assertThat(depois.ativa(hoje)).isFalse();

        for (int d = 1; d <= 50; d++) {
            depois.registrar(hoje.withDayOfMonth(1).plusDays(d % 28), JSearchFonte.TERMOS.size());
        }
        assertThat(depois.pedidosNoMes(hoje)).isGreaterThan(JSearchFonte.LIMITE_MENSAL);
        assertThat(depois.ativa(hoje.withDayOfMonth(29))).as("passou do limite do mês").isFalse();
        assertThat(depois.ativa(LocalDate.of(2026, 12, 1))).as("mês novo zera").isTrue();
    }
}
