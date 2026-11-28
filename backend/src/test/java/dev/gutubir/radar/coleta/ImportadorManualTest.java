package dev.gutubir.radar.coleta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.gutubir.radar.vaga.Vaga;
import org.junit.jupiter.api.Test;

class ImportadorManualTest {

    ImportadorManual imp = new ImportadorManual();

    @Test
    void textoColadoViraVaga() {
        Vaga v = imp.importar("https://www.linkedin.com/jobs/view/123?trk=x",
                "\n  Desenvolvedor Java Júnior\nEmpresa Legal · Florianópolis, SC (Híbrido)\nRequisitos: Java, Spring");
        assertThat(v.fonte()).isEqualTo("linkedin");
        assertThat(v.titulo()).isEqualTo("Desenvolvedor Java Júnior");
        assertThat(v.url()).isEqualTo("https://www.linkedin.com/jobs/view/123?trk=x");
        assertThat(v.descricao()).contains("Requisitos: Java, Spring");
        assertThat(v.modelo()).isEqualTo("hibrido");
        assertThat(v.cidade()).isEqualTo("Florianópolis");
    }

    @Test
    void textoSemUrlGeraIdEstavel() {
        Vaga a = imp.importar(null, "Dev Jr\nRemoto\nJava");
        Vaga b = imp.importar("", "Dev Jr\nRemoto\nJava");
        assertThat(a.id()).isEqualTo(b.id());
        assertThat(a.fonte()).isEqualTo("manual");
        assertThat(a.modelo()).isEqualTo("remoto");
    }

    @Test
    void linkedinSemTextoPedeParaColar() {
        assertThatThrownBy(() -> imp.importar("https://www.linkedin.com/jobs/view/123", null))
                .isInstanceOf(BloqueadoException.class)
                .hasMessageContaining("cole o texto");
    }

    @Test
    void reconheceFonte() {
        assertThat(ImportadorManual.fontePorUrl("https://br.indeed.com/viewjob?jk=1")).isEqualTo("indeed");
        assertThat(ImportadorManual.fontePorUrl("https://empresa.gupy.io/job/abc")).isEqualTo("gupy");
        assertThat(ImportadorManual.fontePorUrl("https://outra.com/vaga")).isEqualTo("manual");
    }
}
