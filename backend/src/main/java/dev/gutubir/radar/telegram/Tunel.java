package dev.gutubir.radar.telegram;

import dev.gutubir.radar.Segredos;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * O túnel do Cloudflare que deixa abrir o Radar fora de casa (com a senha RADAR_SENHA). O endereço muda a cada vez que
 * o túnel liga; o cloudflared conta qual é numa porta local (20241 a 20245, caminho /quicktunnel).
 */
@Component
public class Tunel {

    private static final Logger log = LoggerFactory.getLogger(Tunel.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final List<String> CAMINHOS = List.of(
            "C:\\Program Files (x86)\\cloudflared\\cloudflared.exe", "C:\\Program Files\\cloudflared\\cloudflared.exe");

    private final Path home;
    private final int porta;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(1)).build();
    private Process processo;

    public Tunel(@Value("${radar.home:.}") String home, @Value("${server.port:8080}") int porta) {
        this.home = Path.of(home);
        this.porta = porta;
    }

    /**
     * O endereço do túnel ligado neste computador que leva ao Radar, se houver. Pode haver túneis de outros projetos:
     * só vale o que aponta para a porta do Radar.
     */
    public Optional<String> endereco() {
        for (int p = 20241; p <= 20245; p++) {
            try {
                if (!apontaParaORadar(ler(p, "/config"))) {
                    continue;
                }
                String host = JSON.readTree(ler(p, "/quicktunnel")).path("hostname").asString("");
                if (!host.isBlank()) {
                    return Optional.of("https://" + host);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Optional.empty();
            } catch (Exception e) {
                // nada nesta porta
            }
        }
        return Optional.empty();
    }

    private String ler(int porta, String caminho) throws java.io.IOException, InterruptedException {
        HttpRequest req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + porta + caminho))
                .timeout(Duration.ofSeconds(2)).GET().build();
        HttpResponse<String> r = http.send(req, HttpResponse.BodyHandlers.ofString());
        if (r.statusCode() != 200) {
            throw new java.io.IOException("HTTP " + r.statusCode());
        }
        return r.body();
    }

    /** A configuração do cloudflared diz para onde ele manda as visitas ("service": "http://localhost:8080"). */
    boolean apontaParaORadar(String config) {
        for (var regra : JSON.readTree(config).path("config").path("ingress")) {
            String s = regra.path("service").asString("");
            if (s.matches("https?://(localhost|127\\.0\\.0\\.1):" + porta + "/?")) {
                return true;
            }
        }
        return false;
    }

    /** Devolve o endereço; se o túnel estiver desligado, liga e espera o endereço sair (até 45 s). */
    public synchronized String ligar() throws IOException, InterruptedException {
        Optional<String> atual = endereco();
        if (atual.isPresent()) {
            return atual.get();
        }
        String senha = Segredos.ler(home.resolve(".env"), "RADAR_SENHA");
        if (senha == null || senha.isBlank()) {
            throw new IOException("falta RADAR_SENHA no .env: sem senha o Radar não abre pelo túnel");
        }
        String exe = CAMINHOS.stream().filter(c -> Files.exists(Path.of(c))).findFirst().orElse("cloudflared");
        Path logArquivo = home.resolve("dados").resolve("tunel.log");
        Files.createDirectories(logArquivo.getParent());
        processo = new ProcessBuilder(exe, "tunnel", "--no-autoupdate", "--url", "http://localhost:" + porta)
                .redirectErrorStream(true).redirectOutput(logArquivo.toFile()).start();
        for (int i = 0; i < 45; i++) {
            Thread.sleep(1000);
            if (!processo.isAlive()) {
                throw new IOException("o cloudflared fechou sozinho; veja dados/tunel.log");
            }
            Optional<String> e = endereco();
            if (e.isPresent()) {
                log.info("Túnel ligado: {}", e.get());
                return e.get();
            }
        }
        throw new IOException("o túnel não respondeu em 45 segundos; veja dados/tunel.log");
    }

    /** Desliga o túnel que o próprio Radar ligou (também ao fechar o Radar). O de um terminal aberto à mão fica. */
    @jakarta.annotation.PreDestroy
    public synchronized boolean desligar() {
        if (processo == null || !processo.isAlive()) {
            return false;
        }
        processo.destroy();
        processo = null;
        return true;
    }
}
