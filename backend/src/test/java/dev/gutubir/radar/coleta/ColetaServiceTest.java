package dev.gutubir.radar.coleta;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.match.Classificador;
import dev.gutubir.radar.perfil.PerfilService;
import dev.gutubir.radar.tech.DicionarioTech;
import dev.gutubir.radar.tech.ExtratorTech;
import dev.gutubir.radar.vaga.Faixa;
import dev.gutubir.radar.vaga.Vaga;
import dev.gutubir.radar.vaga.VagaRepository;
import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class ColetaServiceTest {

    @TempDir
    Path tmp;

    VagaRepository repo;
    PerfilService perfil = new PerfilService(Path.of("src/test/resources/perfil-exemplo.yaml"));

    @BeforeEach
    void setUp() {
        repo = new VagaRepository(new DriverManagerDataSource("jdbc:sqlite:" + tmp.resolve("t.db")));
    }

    ColetaService servico(FonteVagas... fontes) {
        return new ColetaService(List.of(fontes), new FiltroVagas(), new ExtratorTech(new DicionarioTech()),
                new Classificador(), repo, perfil);
    }

    static FonteVagas fonte(String nome, List<Vaga> vagas) {
        return new FonteVagas() {
            public String nome() {
                return nome;
            }

            public List<Vaga> buscar() {
                return vagas;
            }
        };
    }

    static Vaga v(String titulo, String url, String desc) {
        return Vaga.nova("gupy", titulo, "Empresa", "", "", "remoto", url, desc, null);
    }

    @Test
    void filtraClassificaEGrava() {
        var s = servico(fonte("gupy", List.of(
                v("Desenvolvedor Java Júnior", "https://a/1", "Requisitos: Java, Spring Boot"),
                v("Desenvolvedor Sênior", "https://a/2", "Requisitos: Java"),
                v("Desenvolvedor PHP Jr", "https://a/3", "Requisitos: PHP, Laravel, Vue.js"))));

        ResultadoColeta r = s.coletar();

        assertThat(r.novas()).isEqualTo(2);
        assertThat(r.erros()).isEmpty();
        assertThat(repo.listar()).extracting(Vaga::titulo)
                .containsExactlyInAnyOrder("Desenvolvedor Java Júnior", "Desenvolvedor PHP Jr");
        Vaga java = repo.listar().stream().filter(x -> x.titulo().contains("Java")).findFirst().orElseThrow();
        assertThat(java.faixa()).isEqualTo(Faixa.COMBINA);
        assertThat(java.obrigatorias()).contains("Java", "Spring Boot");
    }

    @Test
    void fonteQueFalhaNaoDerrubaAsOutras() {
        FonteVagas quebrada = new FonteVagas() {
            public String nome() {
                return "indeed";
            }

            public List<Vaga> buscar() throws IOException {
                throw new IOException("HTTP 403");
            }
        };
        var s = servico(quebrada, fonte("gupy", List.of(v("Dev Jr", "https://a/9", "Java"))));

        ResultadoColeta r = s.coletar();

        assertThat(r.novas()).isEqualTo(1);
        assertThat(r.erros()).containsKey("indeed");
        assertThat(r.erros().get("indeed")).contains("403");
    }

    @Test
    void segundaColetaNaoDuplica() {
        var s = servico(fonte("gupy", List.of(v("Dev Jr", "https://a/9?x=1", "Java"))));
        s.coletar();
        assertThat(s.coletar().novas()).isZero();
        assertThat(repo.listar()).hasSize(1);
    }
}
