package dev.gutubir.radar.preparar;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.perfil.PerfilLoader;
import dev.gutubir.radar.telegram.Cartoes;
import dev.gutubir.radar.vaga.Faixa;
import dev.gutubir.radar.vaga.Vaga;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

class ResumoEntrevistaTest {

    Perfil perfil = PerfilLoader.carregar(Path.of("src/test/resources/perfil-exemplo.yaml"));

    Vaga vaga = Vaga.nova("gupy", "Dev Backend Jr", "ACME & Cia", "", "", "remoto", "https://acme.gupy.io/jobs/1", "",
            null).comClassificacao(List.of("Java", "Spring Boot", "C#", "Kubernetes"), List.of("Docker", "AWS"),
            Faixa.PARCIAL, List.of("Kubernetes"));

    @Test
    void mostraONivelDeCadaTecnologiaOQueCitarEOQueRevisar() {
        var r = ResumoEntrevista.montar(perfil, vaga);

        assertThat(r.pede()).extracting(ResumoEntrevista.Tech::nivel)
                .containsExactly("usa", "usa", "estudando", "não tem");
        assertThat(r.citar()).first().satisfies(c -> {
            assertThat(c.nome()).isEqualTo("Estoque");
            assertThat(c.tecnologias()).containsExactly("Java", "Spring Boot");
        });
        // o que não usa no dia a dia, e diferencial que não tem
        assertThat(r.revisar()).containsExactly("C#", "Kubernetes", "AWS");
        assertThat(r.perguntas()).isNotEmpty();

        String t = ResumoEntrevista.telegram(vaga, r);
        assertThat(t).contains("Entrevista: Dev Backend Jr</b> na <b>ACME &amp; Cia", "📘 C# (estudando)",
                "❌ Kubernetes (não tem)", "<b>Estoque</b> (Java, Spring Boot)", "Perguntas para levar");
    }

    @Test
    void cartaoMostraOQueFaltaEOQueEstaEstudandoSeparados() {
        var cartoes = new Cartoes(v -> null, () -> perfil);
        assertThat(cartoes.falta(vaga)).isEqualTo("Falta: Kubernetes · estudando: C#");
        Vaga soEstudo = vaga.comClassificacao(List.of("Java", "C#"), List.of(), Faixa.PARCIAL, List.of());
        assertThat(cartoes.falta(soEstudo)).isEqualTo("Falta (estudando): C#");
        assertThat(cartoes.texto(soEstudo)).contains("🟡 Quase lá", "Falta (estudando): C#");
    }
}
