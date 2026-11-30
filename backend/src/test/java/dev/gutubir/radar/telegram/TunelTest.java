package dev.gutubir.radar.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TunelTest {

    static String config(String servico) {
        return "{\"version\":-1,\"config\":{\"ingress\":[{\"hostname\":\"\",\"service\":\"" + servico + "\"}]}}";
    }

    @Test
    void soValeOTunelQueLevaAoRadar() {
        Tunel t = new Tunel(".", 8080);
        assertThat(t.apontaParaORadar(config("http://localhost:8080"))).isTrue();
        assertThat(t.apontaParaORadar(config("http://127.0.0.1:8080/"))).isTrue();
        // túnel de outro projeto no mesmo computador
        assertThat(t.apontaParaORadar(config("http://localhost:8765"))).isFalse();
        assertThat(t.apontaParaORadar(config("http://localhost:80800"))).isFalse();
    }
}
