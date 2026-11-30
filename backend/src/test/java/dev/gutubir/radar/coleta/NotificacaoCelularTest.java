package dev.gutubir.radar.coleta;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.salario.EstimadorSalario;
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

    @Test
    void soAvisaCombinaEQuaseLaComCombinaPrimeiro() {
        var fora = vaga("Dev PHP Jr", Faixa.FORA, List.of("PHP", "Laravel", "Vue"));
        var quase = vaga("Dev Fullstack Jr", Faixa.PARCIAL, List.of("Docker"));
        var combina = vaga("Dev Java Jr", Faixa.COMBINA, List.of());
        assertThat(NotificacaoCelular.escolher(List.of(fora, quase, combina))).containsExactly(combina, quase);
    }

    @Test
    void mensagemDoTelegramTemCargoEmpresaSalarioOQueFaltaELink() {
        var vagas = List.of(vaga("Dev Java Jr", Faixa.COMBINA, List.of()),
                vaga("Dev <Fullstack> & Cloud", Faixa.PARCIAL, List.of("Docker", "AWS")));

        String t = NotificacaoCelular.textoTelegram(vagas, false, v -> "R$ 3.000 a 5.000 (estimativa)");

        assertThat(t).startsWith("🔔 <b>2 vagas novas no Radar</b>")
                .contains("✅ <b>Combina</b>", "🟡 <b>Quase lá</b>")
                .contains("<b>Dev Java Jr</b>\nDB1 Group · Remoto · R$ 3.000 a 5.000 (estimativa)")
                .contains("Dev &lt;Fullstack&gt; &amp; Cloud") // HTML do Telegram escapado
                .contains("Falta: Docker, AWS")
                .contains("<a href=\"https://db1.inhire.app/vagas/abc/11\">Abrir vaga</a>");
        assertThat(t.indexOf("Combina")).isLessThan(t.indexOf("Quase lá"));
    }

    @Test
    void maisDeDezVagasMostraDezEContaORestoNoRadar() {
        var vagas = IntStream.range(0, 13).mapToObj(i -> vaga("Dev " + i, Faixa.COMBINA, List.of())).toList();
        assertThat(NotificacaoCelular.textoTelegram(vagas, false, v -> null))
                .contains("13 vagas novas", "Dev 9", "E mais 3 no Radar.").doesNotContain("Dev 10");
        assertThat(NotificacaoCelular.discord(vagas, false, v -> null)).contains("E mais 3 no Radar.")
                .doesNotContain("Dev 10");
    }

    @Test
    void semChaveNoEnvNaoMandaNada(@TempDir Path home) {
        List<Pedido> pedidos = new ArrayList<>();
        var n = new NotificacaoCelular(home.toString(), new EstimadorSalario(), (u, j) -> {
            pedidos.add(new Pedido(u, j));
            return "{}";
        });
        n.avisar(new ResultadoColeta(Instant.now(), 1, 1, Map.of(), Map.of(),
                List.of(vaga("Dev Java Jr", Faixa.COMBINA, List.of()))));
        assertThat(pedidos).isEmpty();
    }

    @Test
    void coletaSemVagaBoaNaoMandaNada(@TempDir Path home) throws IOException {
        Files.writeString(home.resolve(".env"), "DISCORD_WEBHOOK_URL=https://discord.com/api/webhooks/1/x\n");
        List<Pedido> pedidos = new ArrayList<>();
        var n = new NotificacaoCelular(home.toString(), new EstimadorSalario(), (u, j) -> {
            pedidos.add(new Pedido(u, j));
            return "{}";
        });
        n.avisar(new ResultadoColeta(Instant.now(), 1, 0, Map.of(), Map.of(),
                List.of(vaga("Dev PHP Jr", Faixa.FORA, List.of("PHP")))));
        assertThat(pedidos).isEmpty();
    }

    @Test
    void telegramDescobreOChatPelaMensagemMandadaAoBotEGuarda(@TempDir Path home) throws IOException {
        Files.writeString(home.resolve(".env"), "TELEGRAM_BOT_TOKEN=123:abc\n");
        List<Pedido> pedidos = new ArrayList<>();
        var n = new NotificacaoCelular(home.toString(), new EstimadorSalario(), (u, j) -> {
            pedidos.add(new Pedido(u, j));
            return u.getPath().endsWith("/getUpdates")
                    ? "{\"ok\":true,\"result\":[{\"message\":{\"chat\":{\"id\":987654,\"type\":\"private\"}}}]}"
                    : "{\"ok\":true}";
        });
        var vagas = List.of(vaga("Dev Java Jr", Faixa.COMBINA, List.of()));

        assertThat(n.enviar(vagas, false)).containsEntry("telegram", "ok");
        assertThat(n.enviar(vagas, false)).containsEntry("telegram", "ok");

        // getUpdates só na primeira vez; depois o chat sai de dados/telegram-chat.txt
        assertThat(pedidos).extracting(p -> p.uri().getPath())
                .containsExactly("/bot123:abc/getUpdates", "/bot123:abc/sendMessage", "/bot123:abc/sendMessage");
        assertThat(pedidos.get(1).json()).contains("\"chat_id\":\"987654\"", "\"parse_mode\":\"HTML\"");
        assertThat(Files.readString(home.resolve("dados/telegram-chat.txt"))).isEqualTo("987654");
    }

    @Test
    void telegramSemMensagemAoBotExplicaOQueFazer(@TempDir Path home) throws IOException {
        Files.writeString(home.resolve(".env"), "TELEGRAM_BOT_TOKEN=123:abc\n");
        var n = new NotificacaoCelular(home.toString(), new EstimadorSalario(), (u, j) -> "{\"ok\":true,\"result\":[]}");
        assertThat(n.enviar(List.of(vaga("Dev Java Jr", Faixa.COMBINA, List.of())), true).get("telegram"))
                .contains("mande qualquer mensagem para o seu bot");
    }

    @Test
    void discordComTelegramFalhandoAindaRecebe(@TempDir Path home) throws IOException {
        Files.writeString(home.resolve(".env"),
                "TELEGRAM_BOT_TOKEN=123:abc\nTELEGRAM_CHAT_ID=55\nDISCORD_WEBHOOK_URL=https://discord.com/api/webhooks/1/x\n");
        List<Pedido> pedidos = new ArrayList<>();
        var n = new NotificacaoCelular(home.toString(), new EstimadorSalario(), (u, j) -> {
            if (u.getHost().equals("api.telegram.org")) {
                throw new IOException("api.telegram.org respondeu HTTP 401");
            }
            pedidos.add(new Pedido(u, j));
            return "";
        });

        var r = n.enviar(List.of(vaga("Dev Fullstack Jr", Faixa.PARCIAL, List.of("Docker"))), false);

        assertThat(r).containsEntry("telegram", "api.telegram.org respondeu HTTP 401").containsEntry("discord", "ok");
        assertThat(pedidos.get(0).json()).contains("\"embeds\"", "Dev Fullstack Jr", "Quase lá", "Falta: Docker",
                "\"url\":\"https://db1.inhire.app/vagas/abc/16\"");
    }
}
