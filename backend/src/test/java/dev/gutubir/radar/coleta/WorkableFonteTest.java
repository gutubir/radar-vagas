package dev.gutubir.radar.coleta;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.vaga.Vaga;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Workable, com a resposta da API pública (apply.workable.com/api/v1/widget/accounts/empresa) encurtada. */
class WorkableFonteTest {

    static final String WORKABLE = """
            {"name":"Empresa X","jobs":[
             {"title":"Desenvolvedor Júnior Java","url":"https://apply.workable.com/empresax/j/AAA111/",
              "shortlink":"https://apply.workable.com/j/AAA111","published_on":"2026-11-20","created_at":"2026-11-19",
              "location":{"city":"","region":"","country":"Brazil","country_code":"BR","telecommuting":true,
                          "workplace_type":"remote","location_str":"Brazil"},
              "description":"<p>Você vai programar.</p>","full_description":"<ul><li>Java</li><li>Spring Boot</li></ul>"},
             {"title":"Estágio em Tecnologia","url":"https://apply.workable.com/empresax/j/BBB222/",
              "published_on":"2026-11-21",
              "location":{"city":"Florianópolis","region":"Santa Catarina","country":"Brazil","country_code":"BR",
                          "telecommuting":false,"workplace_type":"hybrid","location_str":"Florianópolis, Santa Catarina, Brazil"},
              "description":"<p>Estágio</p>"},
             {"title":"Junior Developer","url":"https://apply.workable.com/empresax/j/CCC333/",
              "published_on":"2026-11-21",
              "location":{"city":"London","country":"United Kingdom","country_code":"GB","telecommuting":false,
                          "location_str":"London, United Kingdom"},
              "description":"<p>UK</p>"},
             {"title":"","url":"https://apply.workable.com/empresax/j/DDD444/",
              "location":{"country_code":"BR","location_str":"Brazil"}}
            ]}""";

    @Test
    void soFicaComVagasDoBrasilEJuntaAsDescricoes() {
        List<Vaga> vagas = WorkableFonte.converter(WORKABLE, "Empresa X");

        assertThat(vagas).extracting(Vaga::titulo).containsExactly("Desenvolvedor Júnior Java", "Estágio em Tecnologia");
        Vaga remota = vagas.get(0);
        assertThat(remota.fonte()).isEqualTo("workable");
        assertThat(remota.empresa()).isEqualTo("Empresa X");
        assertThat(remota.modelo()).isEqualTo("remoto");
        assertThat(remota.cidade()).isEmpty();
        assertThat(remota.url()).isEqualTo("https://apply.workable.com/empresax/j/AAA111/");
        assertThat(remota.descricao()).contains("Você vai programar.", "- Java", "- Spring Boot").doesNotContain("<p>");
        assertThat(remota.publicadaEm()).isNotNull();

        Vaga floripa = vagas.get(1);
        assertThat(floripa.modelo()).isEqualTo("hibrido");
        assertThat(floripa.cidade()).isEqualTo("Florianópolis");
        assertThat(floripa.uf()).isEqualTo("SC");
    }

    @Test
    void semNomeNoArquivoUsaONomeDaContaOuOCodigo(@TempDir Path home) throws Exception {
        Files.writeString(home.resolve(WorkableFonte.ARQUIVO), "empresax\n");
        var fonte = new WorkableFonte(home.toString(), (uri, empresa) -> {
            assertThat(uri.toString())
                    .isEqualTo("https://apply.workable.com/api/v1/widget/accounts/empresax?details=true");
            return WORKABLE;
        });
        assertThat(fonte.buscar()).extracting(Vaga::empresa).containsOnly("Empresa X");
    }

    @Test
    void aListaAceitaOLinkDaPagina() {
        assertThat(ListaEmpresas.ler("https://apply.workable.com/empresax/j/AAA111/\nhttps://empresay.workable.com/",
                WorkableFonte.LINK)).containsOnlyKeys("empresax", "empresay");
    }
}
