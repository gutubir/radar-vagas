package dev.gutubir.radar.match;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.perfil.Nivel;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.tech.Requisitos;
import dev.gutubir.radar.vaga.Faixa;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ClassificadorTest {

    Perfil perfil = new Perfil(null, null, null, null, null,
            Map.of("Java", Nivel.USA, "Spring Boot", Nivel.USA, "SQL", Nivel.USA, "React", Nivel.USA,
                    "Docker", Nivel.BASICO, "C#", Nivel.ESTUDO, "Git", Nivel.USA),
            null, null, null, null);
    Classificador c = new Classificador();

    Classificacao classificar(List<String> obrig, List<String> desej) {
        return c.classificar(new Requisitos(obrig, desej), perfil);
    }

    @Test
    void temTudoCombina() {
        Classificacao r = classificar(List.of("Java", "Spring Boot", "Docker"), List.of("Kafka"));
        assertThat(r.faixa()).isEqualTo(Faixa.COMBINA);
        assertThat(r.faltando()).isEmpty();
    }

    @Test
    void umaEmEstudoAindaCombina() {
        Classificacao r = classificar(List.of("Java", "C#"), List.of());
        assertThat(r.faixa()).isEqualTo(Faixa.COMBINA);
        assertThat(r.emEstudo()).containsExactly("C#");
    }

    @Test
    void faltandoDuasEhParcial() {
        Classificacao r = classificar(List.of("Java", "Kotlin", "AWS"), List.of());
        assertThat(r.faixa()).isEqualTo(Faixa.PARCIAL);
        assertThat(r.faltando()).containsExactlyInAnyOrder("Kotlin", "AWS");
    }

    @Test
    void faltandoTresEhFora() {
        assertThat(classificar(List.of("Java", "Kotlin", "AWS", "Go"), List.of()).faixa()).isEqualTo(Faixa.FORA);
    }

    @Test
    void nenhumaObrigatoriaAtendidaEhFora() {
        assertThat(classificar(List.of("PHP"), List.of()).faixa()).isEqualTo(Faixa.FORA);
    }

    @Test
    void vagaSemSecoesComSeisTechsDasQuaisTemCincoNaoEhFora() {
        Classificacao r = classificar(List.of("Java", "Spring Boot", "SQL", "React", "Git", "Kubernetes"), List.of());
        assertThat(r.faixa()).isEqualTo(Faixa.PARCIAL);
    }

    @Test
    void desejaveisNaoMudamAFaixa() {
        assertThat(classificar(List.of("Java"), List.of("Kotlin", "AWS", "Go", "Rust")).faixa())
                .isEqualTo(Faixa.COMBINA);
    }

    @Test
    void semTecnologiaDetectadaEhParcial() {
        assertThat(classificar(List.of(), List.of()).faixa()).isEqualTo(Faixa.PARCIAL);
    }

    @Test
    void vagaSemSecoesNuncaEhFora() {
        Classificacao r = c.classificar(new Requisitos(List.of("Java", "Kotlin", "Go", "AWS"), List.of(), false), perfil);
        assertThat(r.faixa()).isEqualTo(Faixa.PARCIAL);
    }
}
