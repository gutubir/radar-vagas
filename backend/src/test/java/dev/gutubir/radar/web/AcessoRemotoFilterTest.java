package dev.gutubir.radar.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class AcessoRemotoFilterTest {

    static MockHttpServletRequest pedido(boolean pelTunel, String senha) {
        var req = new MockHttpServletRequest("GET", "/api/vagas");
        req.setRemoteAddr("127.0.0.1");
        if (pelTunel) {
            req.addHeader("Cf-Connecting-IP", "200.1.2.3");
        }
        if (senha != null) {
            req.addHeader("Authorization", "Basic "
                    + Base64.getEncoder().encodeToString(("rafael:" + senha).getBytes(StandardCharsets.UTF_8)));
        }
        return req;
    }

    static int status(AcessoRemotoFilter f, MockHttpServletRequest req) throws Exception {
        var resp = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        f.doFilter(req, resp, chain);
        return chain.getRequest() != null ? 200 : resp.getStatus();
    }

    @Test
    void noProprioComputadorNaoPedeSenha(@TempDir Path home) throws Exception {
        assertThat(status(new AcessoRemotoFilter(home.toString()), pedido(false, null))).isEqualTo(200);
    }

    @Test
    void pelotunelSemSenhaNoEnvFicaFechado(@TempDir Path home) throws Exception {
        assertThat(status(new AcessoRemotoFilter(home.toString()), pedido(true, "qualquer"))).isEqualTo(403);
    }

    @Test
    void peloTunelPedeASenhaDoEnv(@TempDir Path home) throws Exception {
        Files.writeString(home.resolve(".env"), "RADAR_SENHA=s3nh4-boa\n");
        var f = new AcessoRemotoFilter(home.toString());
        assertThat(status(f, pedido(true, null))).isEqualTo(401);
        assertThat(status(f, pedido(true, "errada"))).isEqualTo(401);
        assertThat(status(f, pedido(true, "s3nh4-boa"))).isEqualTo(200);
        var deOutraMaquina = pedido(false, null);
        deOutraMaquina.setRemoteAddr("192.168.0.20");
        assertThat(status(f, deOutraMaquina)).isEqualTo(401);
    }
}
