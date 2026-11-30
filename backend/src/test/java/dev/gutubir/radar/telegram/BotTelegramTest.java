package dev.gutubir.radar.telegram;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.coleta.ColetaService;
import dev.gutubir.radar.coleta.FiltroVagas;
import dev.gutubir.radar.coleta.ImportadorManual;
import dev.gutubir.radar.match.Classificador;
import dev.gutubir.radar.perfil.PerfilService;
import dev.gutubir.radar.tech.DicionarioTech;
import dev.gutubir.radar.tech.ExtratorTech;
import dev.gutubir.radar.vaga.Etapas;
import dev.gutubir.radar.vaga.Faixa;
import dev.gutubir.radar.vaga.Status;
import dev.gutubir.radar.vaga.Vaga;
import dev.gutubir.radar.vaga.VagaRepository;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class BotTelegramTest {

    record Pedido(String metodo, JsonNode corpo) {}

    static final JsonMapper JSON = JsonMapper.builder().build();

    @TempDir
    Path home;

    VagaRepository repo;
    List<Pedido> pedidos = new ArrayList<>();
    List<Object> eventos = new ArrayList<>();
    BotTelegram bot;
    Vaga vaga;

    @BeforeEach
    void setUp() throws IOException {
        Files.writeString(home.resolve(".env"), "TELEGRAM_BOT_TOKEN=123:abc\n");
        repo = new VagaRepository(new DriverManagerDataSource("jdbc:sqlite:" + home.resolve("t.db")));
        TelegramApi api = new TelegramApi(home.toString(), (URI u, String j) -> {
            String metodo = u.getPath().substring(u.getPath().lastIndexOf('/') + 1);
            pedidos.add(new Pedido(metodo, JSON.readTree(j)));
            return "{\"ok\":true,\"result\":{\"message_id\":1}}";
        }, (u, c, a, l) -> "{}");
        PerfilService perfil = new PerfilService(Path.of("src/test/resources/perfil-exemplo.yaml"));
        ColetaService coleta = new ColetaService(List.of(), new FiltroVagas(), new ExtratorTech(new DicionarioTech()),
                new Classificador(), repo, perfil);
        bot = new BotTelegram(api, repo, new Etapas(repo, eventos::add), coleta, new ImportadorManual(), null, perfil,
                new Cartoes(v -> null, perfil::atual), new Tunel(home.toString(), 8080), false);
        vaga = Vaga.nova("gupy", "Dev Java Jr", "ACME", "", "", "remoto", "https://acme.gupy.io/jobs/1",
                "Requisitos: Java", Instant.now()).comClassificacao(List.of("Java"), List.of(), Faixa.COMBINA, List.of());
        repo.salvarSeNova(vaga);
    }

    JsonNode mensagem(long chat, String texto) {
        return JSON.readTree("""
                {"update_id": 1, "message": {"message_id": 7, "date": %d, "chat": {"id": %d, "type": "private"},
                 "text": %s}}""".formatted(Instant.now().getEpochSecond(), chat, JSON.writeValueAsString(texto)));
    }

    JsonNode clique(long chat, String dado) {
        return JSON.readTree("""
                {"update_id": 2, "callback_query": {"id": "q1", "data": "%s",
                 "message": {"message_id": 40, "chat": {"id": %d, "type": "private"}}}}""".formatted(dado, chat));
    }

    @Test
    void primeiraPessoaAFalarViraODonoEOutrasSaoIgnoradas() throws Exception {
        bot.tratar(mensagem(111, "/ajuda"));
        assertThat(Files.readString(home.resolve("dados/telegram-chat.txt"))).isEqualTo("111");
        assertThat(pedidos).extracting(Pedido::metodo).containsExactly("sendMessage");
        assertThat(pedidos.get(0).corpo().path("text").asString()).contains("/link");

        pedidos.clear();
        bot.tratar(mensagem(222, "/ajuda"));
        bot.tratar(clique(222, "c:" + vaga.id()));
        assertThat(repo.buscar(vaga.id()).orElseThrow().status()).isEqualTo(Status.NOVA);
        assertThat(pedidos).extracting(Pedido::metodo).containsExactly("answerCallbackQuery");
        assertThat(pedidos.get(0).corpo().path("text").asString()).contains("pessoal");
    }

    @Test
    void candidateiMudaASituacaoRegistraADataEDeixaDesfazer() throws Exception {
        bot.tratar(mensagem(111, "/ajuda"));
        pedidos.clear();

        bot.tratar(clique(111, "c:" + vaga.id()));

        assertThat(repo.buscar(vaga.id()).orElseThrow().status()).isEqualTo(Status.CANDIDATADO);
        assertThat(repo.etapas(vaga.id())).extracting(VagaRepository.Etapa::status).containsExactly(Status.CANDIDATADO);
        assertThat(pedidos).extracting(Pedido::metodo).containsExactly("answerCallbackQuery", "editMessageText");
        JsonNode edicao = pedidos.get(1).corpo();
        assertThat(edicao.path("text").asString()).contains("Situação: <i>Candidatei</i>");
        assertThat(edicao.toString()).contains("u:" + vaga.id() + ":NOVA");

        bot.tratar(clique(111, "u:" + vaga.id() + ":NOVA"));
        assertThat(repo.buscar(vaga.id()).orElseThrow().status()).isEqualTo(Status.NOVA);
        assertThat(repo.etapas(vaga.id())).isEmpty();
    }

    @Test
    void entrevistaPublicaOEventoParaMandarACola() throws Exception {
        bot.tratar(mensagem(111, "/ajuda"));
        repo.atualizar(vaga.comStatus(Status.CANDIDATADO));
        bot.tratar(clique(111, "e:" + vaga.id()));
        assertThat(eventos).singleElement().isInstanceOfSatisfying(Etapas.Mudou.class,
                m -> assertThat(m.anterior()).isEqualTo(Status.CANDIDATADO));
    }

    @Test
    void vagaColadaComTextoEntraClassificada() throws Exception {
        bot.tratar(mensagem(111, "/ajuda"));
        pedidos.clear();
        bot.tratar(mensagem(111, """
                🚀 VAGA
                Desenvolvedor Backend Júnior
                Empresa: Beta Tech
                Remoto, CLT. Requisitos: Java, Spring Boot e SQL. Diferenciais: Docker.
                https://beta.inhire.app/vagas/123/dev"""));

        Vaga v = repo.listar().stream().filter(x -> x.url().contains("beta.inhire")).findFirst().orElseThrow();
        assertThat(v.titulo()).isEqualTo("Desenvolvedor Backend Júnior");
        assertThat(v.modelo()).isEqualTo("remoto");
        assertThat(v.obrigatorias()).contains("Java", "Spring Boot");
        assertThat(pedidos.get(0).corpo().path("text").asString()).contains("Guardei no Radar", "Desenvolvedor Backend");
    }

    @Test
    void mensagemCurtaSemLinkRecebeAAjuda() throws Exception {
        bot.tratar(mensagem(111, "oi"));
        assertThat(pedidos.get(0).corpo().path("text").asString()).contains("Encaminhe a mensagem");
        assertThat(repo.listar()).hasSize(1);
    }

    @Test
    void linkDoLinkedinSemTextoPedeOTexto() throws Exception {
        bot.tratar(mensagem(111, "https://www.linkedin.com/jobs/view/123"));
        assertThat(pedidos.get(0).corpo().path("text").asString()).contains("copie o texto");
    }

    @Test
    void linkDoPostOriginalQuandoVemEncaminhadoDeCanal() {
        JsonNode m = JSON.readTree("""
                {"forward_origin": {"type": "channel", "chat": {"username": "CafeinaVagas"}, "message_id": 321}}""");
        assertThat(BotTelegram.origem(m)).isEqualTo("https://t.me/CafeinaVagas/321");
        JsonNode comLink = JSON.readTree("""
                {"entities": [{"type": "text_link", "url": "https://x.gupy.io/jobs/9"}]}""");
        assertThat(BotTelegram.links(comLink, "Candidate-se aqui")).containsExactly("https://x.gupy.io/jobs/9");
    }
}
