package dev.gutubir.radar.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class OrigemLocalFilterTest {

    @Test
    void soAceitaPaginasDoProprioComputador() {
        assertThat(OrigemLocalFilter.permitido(null)).isTrue();
        assertThat(OrigemLocalFilter.permitido("http://localhost:8080")).isTrue();
        assertThat(OrigemLocalFilter.permitido("http://127.0.0.1:5173")).isTrue();
        assertThat(OrigemLocalFilter.permitido("https://site-malicioso.com")).isFalse();
        assertThat(OrigemLocalFilter.permitido("http://localhost.evil.com")).isFalse();
    }

    @Test
    void aceitaAPropriaPaginaAbertaPeloTunel() {
        assertThat(OrigemLocalFilter.permitido("https://abc.trycloudflare.com", "abc.trycloudflare.com")).isTrue();
        assertThat(OrigemLocalFilter.permitido("https://site-malicioso.com", "abc.trycloudflare.com")).isFalse();
    }
}
