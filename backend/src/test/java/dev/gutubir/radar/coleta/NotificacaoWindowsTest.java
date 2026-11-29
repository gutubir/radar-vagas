package dev.gutubir.radar.coleta;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NotificacaoWindowsTest {

    static ResultadoColeta r(int novas, int combinam) {
        return new ResultadoColeta(Instant.now(), novas, combinam, Map.of(), Map.of());
    }

    @Test
    void soAvisaQuandoChegaVagaQueCombina() {
        assertThat(NotificacaoWindows.mensagem(r(5, 0), false)).isNull();
        assertThat(NotificacaoWindows.mensagem(r(1, 1), false))
                .containsExactly("1 vaga nova combina com você", "Abra o Radar de Vagas para ver.");
        assertThat(NotificacaoWindows.mensagem(r(5, 3), true))
                .containsExactly("3 vagas novas combinam com você", "E mais 2 vagas novas. Clique para abrir o Radar de Vagas.");
    }

    @Test
    void scriptEscapaAspasEAbreORadarSoQuandoEstaNoAr() {
        String s = NotificacaoWindows.script("Vaga d'ouro", "x", null);
        assertThat(s).contains("'Vaga d''ouro'").doesNotContain("launch");
        assertThat(NotificacaoWindows.script("a", "b", "http://localhost:8080"))
                .contains("activationType=`\"protocol`\" launch=`\"http://localhost:8080`\"");
    }
}
