package dev.gutubir.radar.coleta;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.vaga.Vaga;
import org.junit.jupiter.api.Test;

class FiltroVagasTest {

    FiltroVagas filtro = new FiltroVagas();

    static Vaga v(String titulo, String cidade, String modelo, String descricao) {
        return Vaga.nova("gupy", titulo, "Empresa", cidade, "", modelo, "https://x/" + titulo.hashCode(), descricao, null);
    }

    @Test
    void juniorRemotoPassa() {
        assertThat(filtro.aceita(v("Desenvolvedor Java Júnior", "", "remoto", "Venha trabalhar com a gente."))).isTrue();
    }

    @Test
    void hibridoEmPalhocaPassa() {
        assertThat(filtro.aceita(v("Dev Jr Front-end", "Palhoça", "hibrido", "Vaga híbrida."))).isTrue();
        assertThat(filtro.aceita(v("Estágio em Desenvolvimento", "São José", "presencial", "Estágio."))).isTrue();
    }

    @Test
    void vagaPublicadaHaMaisDe60DiasFora() {
        Vaga velha = Vaga.nova("gupy", "Desenvolvedor Júnior", "E", "", "", "remoto", "https://x/velha", "x",
                java.time.Instant.now().minus(java.time.Duration.ofDays(90)));
        Vaga nova = Vaga.nova("gupy", "Desenvolvedor Júnior", "E", "", "", "remoto", "https://x/nova", "x",
                java.time.Instant.now().minus(java.time.Duration.ofDays(10)));
        assertThat(filtro.aceita(velha)).isFalse();
        assertThat(filtro.aceita(nova)).isTrue();
    }

    @Test
    void plSqlNoTituloNaoEhPleno() {
        assertThat(filtro.aceita(v("Desenvolvedor PL/SQL Júnior", "", "remoto", "Vaga."))).isTrue();
    }

    @Test
    void presencialEmSaoPauloFora() {
        assertThat(filtro.aceita(v("Desenvolvedor Júnior", "São Paulo", "presencial", "Presencial."))).isFalse();
    }

    @Test
    void plenoOuSeniorFora() {
        assertThat(filtro.aceita(v("Desenvolvedor Pleno", "", "remoto", "Buscamos alguém júnior ou pleno."))).isFalse();
        assertThat(filtro.aceita(v("Desenvolvedor Java Sr", "", "remoto", "x"))).isFalse();
        assertThat(filtro.aceita(v("Desenvolvedor Backend II", "", "remoto", "x"))).isFalse();
    }

    @Test
    void remotoQueExigeMorarEmOutroEstadoFora() {
        assertThat(filtro.aceita(v("Desenvolvedor Júnior", "", "remoto",
                "Vaga remota, porém é necessário residir em São Paulo para encontros mensais."))).isFalse();
        assertThat(filtro.aceita(v("Desenvolvedor Júnior", "", "remoto",
                "Vaga remota, necessário residir no Brasil."))).isTrue();
    }

    @Test
    void semNivelNoTituloDependeDaDescricao() {
        assertThat(filtro.aceita(v("Desenvolvedor de Sistemas", "", "remoto", "Nível: Júnior. Requisitos: Java"))).isTrue();
        assertThat(filtro.aceita(v("Desenvolvedor de Sistemas", "", "remoto", "Experiência de 5 anos com Java"))).isFalse();
    }

    @Test
    void vagaEmInglesFora() {
        assertThat(filtro.aceita(v("Junior Software Developer", "", "remoto",
                "We are looking for a junior developer to join our team. You will work with the product team and"
                        + " you should have experience with Java and the cloud."))).isFalse();
    }

    @Test
    void moradiaOlhaSoOLugarLogoDepois() {
        assertThat(filtro.aceita(v("Desenvolvedor Júnior", "", "remoto",
                "Necessário residir em São Paulo. Trabalhamos com scrum."))).isFalse();
        assertThat(filtro.aceita(v("Desenvolvedor Júnior", "", "remoto",
                "Necessário residir em SP; empresa com atuação em todo o Brasil."))).isFalse();
        assertThat(filtro.aceita(v("Desenvolvedor Júnior", "", "remoto",
                "Necessário residir em Santa Catarina."))).isTrue();
    }
}
