package dev.gutubir.radar.coleta;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.telegram.Cartoes;
import dev.gutubir.radar.telegram.TelegramApi;
import dev.gutubir.radar.vaga.Faixa;
import dev.gutubir.radar.vaga.Vaga;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NotificacaoCelularTest {

    static Vaga vaga(String titulo, Faixa faixa, List<String> faltando) {
        Vaga v = Vaga.nova("inhire", titulo, "DB1 Group", "", "", "remoto",
                "https://db1.inhire.app/vagas/abc/" + titulo.length(), "Vaga júnior CLT.", Instant.now());
        return v.comClassificacao(List.of("Java"), List.of(), faixa, faltando);
    }

    record Pedido(URI uri, String json) {}

    static final Cartoes CARTOES = new Cartoes(v -> "R$ 3.000 a 5.000 (estimativa)", () -> null);

    static NotificacaoCelular notificacao(Path home, List<Pedido> pedidos, String resposta) {
        TelegramApi.Http http = (u, j) -> {
            pedidos.add(new Pedido(u, j));
            if (resposta == null) {
                throw new IOException(u.getHost() + " respondeu HTTP 401");
            }
            return resposta;
        };
        return new NotificacaoCelular(home.toString(), new TelegramApi(home.toString(), http, (u, c, a, l) -> "{}"),
                CARTOES, http::post);
    }

    @Test
    void soAvisaCombinaEQuaseLaComCombinaPrimeiro() {
        var fora = vaga("Dev PHP Jr", Faixa.FORA, List.of("PHP", "Laravel", "Vue"));
        var quase = vaga("Dev Fullstack Jr", Faixa.PARCIAL, List.of("Docker"));
        var combina = vaga("Dev Java Jr", Faixa.COMBINA, List.of());
        assertThat(NotificacaoCelular.escolher(List.of(fora, quase, combina))).containsExactly(combina, quase);
    }

    @Test
    void vagaDaTrilhaDevopsNuncaEntraNoAvisoDoCelular() {
        var dev = vaga("Dev Java Jr", Faixa.COMBINA, List.of());
        var devops = vaga("DevOps Júnior", Faixa.COMBINA, List.of());
        assertThat(NotificacaoCelular.escolher(List.of(devops, dev))).containsExactly(dev);
    }

    @Test
    void telegramMandaUmTituloEDepoisCadaVagaComSeusBotoes(@TempDir Path home) throws IOException {
        Files.writeString(home.resolve(".env"), "TELEGRAM_BOT_TOKEN=123:abc\nTELEGRAM_CHAT_ID=55\n");
        List<Pedido> pedidos = new ArrayList<>();
        var vagas = List.of(vaga("Dev Java Jr", Faixa.COMBINA, List.of()),
                vaga("Dev <Fullstack> & Cloud", Faixa.PARCIAL, List.of("Docker", "AWS")));

        assertThat(notificacao(home, pedidos, "{\"ok\":true,\"result\":{}}").enviar(vagas, false))
                .containsEntry("telegram", "ok");

        assertThat(pedidos).hasSize(3);
        assertThat(pedidos.get(0).json()).contains("2 vagas novas no Radar", "\"chat_id\":\"55\"");
        assertThat(pedidos.get(1).json()).contains("✅ Combina", "<b>Dev Java Jr</b>",
                "DB1 Group · Remoto · R$ 3.000 a 5.000 (estimativa)", "Abrir vaga", "\"callback_data\":\"c:",
                "Candidatei", "Descartar", "Currículo");
        assertThat(pedidos.get(2).json()).contains("Dev &lt;Fullstack&gt; &amp; Cloud", "Falta: Docker, AWS");
    }

    @Test
    void maisDeDezVagasMostraDezEContaORestoNoRadar() {
        var vagas = IntStream.range(0, 13).mapToObj(i -> vaga("Dev " + i, Faixa.COMBINA, List.of())).toList();
        assertThat(NotificacaoCelular.cabecalho(vagas, false)).contains("13 vagas novas", "as outras 3 estão no Radar");
        assertThat(NotificacaoCelular.discord(vagas, false, CARTOES)).contains("E mais 3 no Radar.")
                .doesNotContain("Dev 10");
    }

    @Test
    void semChaveNoEnvNaoMandaNada(@TempDir Path home) {
        List<Pedido> pedidos = new ArrayList<>();
        notificacao(home, pedidos, "{}").avisar(new ResultadoColeta(Instant.now(), 1, 1, Map.of(), Map.of(),
                List.of(vaga("Dev Java Jr", Faixa.COMBINA, List.of()))));
        assertThat(pedidos).isEmpty();
    }

    @Test
    void coletaSemVagaBoaNaoMandaNada(@TempDir Path home) throws IOException {
        Files.writeString(home.resolve(".env"), "DISCORD_WEBHOOK_URL=https://discord.com/api/webhooks/1/x\n");
        List<Pedido> pedidos = new ArrayList<>();
        notificacao(home, pedidos, "{}").avisar(new ResultadoColeta(Instant.now(), 1, 0, Map.of(), Map.of(),
                List.of(vaga("Dev PHP Jr", Faixa.FORA, List.of("PHP")))));
        assertThat(pedidos).isEmpty();
    }

    @Test
    void telegramSemMensagemAoBotExplicaOQueFazer(@TempDir Path home) throws IOException {
        Files.writeString(home.resolve(".env"), "TELEGRAM_BOT_TOKEN=123:abc\n");
        var n = notificacao(home, new ArrayList<>(), "{\"ok\":true,\"result\":[]}");
        assertThat(n.enviar(List.of(vaga("Dev Java Jr", Faixa.COMBINA, List.of())), true).get("telegram"))
                .contains("mande qualquer mensagem para o seu bot");
    }

    @Test
    void discordComTelegramFalhandoAindaRecebe(@TempDir Path home) throws IOException {
        Files.writeString(home.resolve(".env"),
                "TELEGRAM_BOT_TOKEN=123:abc\nTELEGRAM_CHAT_ID=55\nDISCORD_WEBHOOK_URL=https://discord.com/api/webhooks/1/x\n");
        List<Pedido> pedidos = new ArrayList<>();
        TelegramApi.Http http = (u, j) -> {
            if (u.getHost().equals("api.telegram.org")) {
                throw new IOException("api.telegram.org respondeu HTTP 401");
            }
            pedidos.add(new Pedido(u, j));
            return "";
        };
        var n = new NotificacaoCelular(home.toString(), new TelegramApi(home.toString(), http, (u, c, a, l) -> "{}"),
                CARTOES, http::post);

        var r = n.enviar(List.of(vaga("Dev Fullstack Jr", Faixa.PARCIAL, List.of("Docker"))), false);

        assertThat(r).containsEntry("telegram", "api.telegram.org respondeu HTTP 401").containsEntry("discord", "ok");
        assertThat(pedidos.get(0).json()).contains("\"embeds\"", "Dev Fullstack Jr", "Quase lá", "Falta: Docker",
                "\"url\":\"https://db1.inhire.app/vagas/abc/16\"");
    }
}
