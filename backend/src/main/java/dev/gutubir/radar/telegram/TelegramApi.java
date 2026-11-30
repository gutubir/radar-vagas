package dev.gutubir.radar.telegram;

import dev.gutubir.radar.Segredos;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * O bot do Telegram do Rafael: token em TELEGRAM_BOT_TOKEN no .env. O chat (a conversa privada com o bot) vem de
 * TELEGRAM_CHAT_ID ou fica guardado em dados/telegram-chat.txt depois da primeira mensagem mandada ao bot.
 * O token vai na URL: mensagens de erro nunca mostram a URL.
 */
@Component
public class TelegramApi {

    /** POST de JSON. Trocado nos testes. */
    @FunctionalInterface
    public interface Http {
        String post(URI uri, String json) throws IOException, InterruptedException;
    }

    /** Manda um arquivo (multipart). Trocado nos testes. */
    @FunctionalInterface
    public interface Upload {
        String enviar(URI uri, String chat, Path arquivo, String legenda) throws IOException, InterruptedException;
    }

    /** Um botão embaixo da mensagem: ou manda {@code dado} de volta ao bot, ou abre {@code url}. */
    public record Botao(String texto, String dado, String url) {
        public static Botao acao(String texto, String dado) {
            return new Botao(texto, dado, null);
        }

        public static Botao link(String texto, String url) {
            return new Botao(texto, null, url);
        }
    }

    static final JsonMapper JSON = JsonMapper.builder().build();
    private static final String BASE = "https://api.telegram.org/bot";

    private final Path env;
    private final Path chatSalvo;
    private final Http http;
    private final Upload upload;

    @Autowired
    public TelegramApi(@Value("${radar.home:.}") String home) {
        this(home, padrao(), uploadPadrao());
    }

    public TelegramApi(String home, Http http, Upload upload) {
        this.env = Path.of(home, ".env");
        this.chatSalvo = Path.of(home, "dados", "telegram-chat.txt");
        this.http = http;
        this.upload = upload;
    }

    public boolean ligado() {
        return token() != null;
    }

    /** O chat autorizado, ou null se ainda ninguém mandou mensagem ao bot. */
    public String chat() {
        String chat = Segredos.ler(env, "TELEGRAM_CHAT_ID");
        if (chat != null) {
            return chat;
        }
        try {
            return Files.exists(chatSalvo) ? Files.readString(chatSalvo).strip() : null;
        } catch (IOException e) {
            return null;
        }
    }

    public void guardarChat(String id) throws IOException {
        Files.createDirectories(chatSalvo.getParent());
        Files.writeString(chatSalvo, id);
    }

    /** Chama um método da API do bot e devolve o "result". */
    public JsonNode chamar(String metodo, ObjectNode corpo) throws IOException, InterruptedException {
        String token = token();
        if (token == null) {
            throw new IOException("TELEGRAM_BOT_TOKEN não está no .env");
        }
        JsonNode resp = JSON.readTree(http.post(URI.create(BASE + token + "/" + metodo), corpo.toString()));
        if (!resp.path("ok").asBoolean(true)) {
            throw new IOException("Telegram: " + resp.path("description").asString("erro"));
        }
        return resp.path("result");
    }

    /** Mensagem em HTML para o chat autorizado; {@code botoes} pode ser null. Devolve a mensagem enviada. */
    public JsonNode mensagem(String html, List<List<Botao>> botoes) throws IOException, InterruptedException {
        ObjectNode corpo = novo().put("chat_id", chatObrigatorio()).put("text", html).put("parse_mode", "HTML")
                .put("disable_web_page_preview", true);
        if (botoes != null && !botoes.isEmpty()) {
            corpo.set("reply_markup", teclado(botoes));
        }
        return chamar("sendMessage", corpo);
    }

    /** Troca o texto e os botões de uma mensagem já mandada (depois de um clique). */
    public void editar(String chat, long mensagem, String html, List<List<Botao>> botoes)
            throws IOException, InterruptedException {
        ObjectNode corpo = novo().put("chat_id", chat).put("message_id", mensagem).put("text", html)
                .put("parse_mode", "HTML").put("disable_web_page_preview", true);
        corpo.set("reply_markup", teclado(botoes == null ? List.of() : botoes));
        try {
            chamar("editMessageText", corpo);
        } catch (IOException e) {
            if (!String.valueOf(e.getMessage()).contains("not modified")) {
                throw e;
            }
        }
    }

    /** Tira o "carregando" do botão clicado e mostra um aviso curto. */
    public void responderBotao(String id, String aviso) throws IOException, InterruptedException {
        chamar("answerCallbackQuery", novo().put("callback_query_id", id).put("text", aviso));
    }

    public void arquivo(Path arquivo, String legenda) throws IOException, InterruptedException {
        String token = token();
        if (token == null) {
            throw new IOException("TELEGRAM_BOT_TOKEN não está no .env");
        }
        upload.enviar(URI.create(BASE + token + "/sendDocument"), chatObrigatorio(), arquivo, legenda);
    }

    /** Espera até {@code segundos} por mensagens e cliques novos. */
    public JsonNode atualizacoes(long offset, int segundos) throws IOException, InterruptedException {
        ObjectNode corpo = novo().put("offset", offset).put("timeout", segundos);
        corpo.putArray("allowed_updates").add("message").add("callback_query");
        return chamar("getUpdates", corpo);
    }

    private String chatObrigatorio() throws IOException {
        String chat = chat();
        if (chat == null) {
            throw new IOException("mande qualquer mensagem para o seu bot no Telegram e tente de novo");
        }
        return chat;
    }

    private String token() {
        return Segredos.ler(env, "TELEGRAM_BOT_TOKEN");
    }

    public static ObjectNode novo() {
        return JSON.createObjectNode();
    }

    static ObjectNode teclado(List<List<Botao>> linhas) {
        ObjectNode t = novo();
        ArrayNode l = t.putArray("inline_keyboard");
        for (List<Botao> linha : linhas) {
            ArrayNode a = l.addArray();
            for (Botao b : linha) {
                ObjectNode o = a.addObject().put("text", b.texto());
                if (b.url() != null) {
                    o.put("url", b.url());
                } else {
                    o.put("callback_data", b.dado());
                }
            }
        }
        return t;
    }

    public static String html(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static HttpClient cliente() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();
    }

    /** POST de JSON com até 40 s de espera (a espera longa do getUpdates é de 20 s). */
    public static Http padrao() {
        HttpClient[] c = new HttpClient[1];
        return (uri, json) -> {
            synchronized (c) {
                if (c[0] == null) {
                    c[0] = cliente();
                }
            }
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(40))
                    .header("Content-Type", "application/json").header("User-Agent", "radar-vagas/0.1 (uso pessoal)")
                    .POST(HttpRequest.BodyPublishers.ofString(json, StandardCharsets.UTF_8)).build();
            HttpResponse<String> resp = c[0].send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() / 100 != 2) {
                // a URL tem o token: a mensagem leva só o site, o código e a explicação do site
                throw new IOException(uri.getHost() + " respondeu HTTP " + resp.statusCode() + explicacao(resp.body()));
            }
            return resp.body();
        };
    }

    static String explicacao(String corpo) {
        try {
            String d = JSON.readTree(corpo).path("description").asString("");
            return d.isEmpty() ? "" : " (" + d + ")";
        } catch (Exception e) {
            return "";
        }
    }

    private static Upload uploadPadrao() {
        return (uri, chat, arquivo, legenda) -> {
            String limite = "radar" + UUID.randomUUID().toString().replace("-", "");
            ByteArrayOutputStream corpo = new ByteArrayOutputStream();
            campo(corpo, limite, "chat_id", chat);
            if (legenda != null) {
                campo(corpo, limite, "caption", legenda);
            }
            corpo.writeBytes(("--" + limite + "\r\nContent-Disposition: form-data; name=\"document\"; filename=\""
                    + arquivo.getFileName().toString().replace("\"", "") + "\"\r\nContent-Type: application/pdf\r\n\r\n")
                    .getBytes(StandardCharsets.UTF_8));
            corpo.writeBytes(Files.readAllBytes(arquivo));
            corpo.writeBytes(("\r\n--" + limite + "--\r\n").getBytes(StandardCharsets.UTF_8));
            HttpRequest req = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(60))
                    .header("Content-Type", "multipart/form-data; boundary=" + limite)
                    .POST(HttpRequest.BodyPublishers.ofByteArray(corpo.toByteArray())).build();
            HttpResponse<String> resp = cliente().send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() / 100 != 2) {
                throw new IOException(uri.getHost() + " respondeu HTTP " + resp.statusCode() + explicacao(resp.body()));
            }
            return resp.body();
        };
    }

    private static void campo(ByteArrayOutputStream out, String limite, String nome, String valor) {
        out.writeBytes(("--" + limite + "\r\nContent-Disposition: form-data; name=\"" + nome + "\"\r\n\r\n" + valor
                + "\r\n").getBytes(StandardCharsets.UTF_8));
    }
}
