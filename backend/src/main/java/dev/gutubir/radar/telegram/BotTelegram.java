package dev.gutubir.radar.telegram;

import static dev.gutubir.radar.telegram.TelegramApi.html;

import dev.gutubir.radar.coleta.BloqueadoException;
import dev.gutubir.radar.coleta.ColetaService;
import dev.gutubir.radar.coleta.ImportadorManual;
import dev.gutubir.radar.perfil.PerfilService;
import dev.gutubir.radar.preparar.PreparoService;
import dev.gutubir.radar.preparar.ResumoEntrevista;
import dev.gutubir.radar.vaga.Etapas;
import dev.gutubir.radar.vaga.Status;
import dev.gutubir.radar.vaga.Vaga;
import dev.gutubir.radar.vaga.VagaRepository;
import jakarta.annotation.PreDestroy;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;

/**
 * Conversa com o bot do Telegram: os botões dos avisos (Candidatei, Descartar, Currículo, Desfazer, etapas dos
 * lembretes), os comandos /link e /ajuda, e vaga encaminhada ou colada, que entra no Radar já classificada.
 * Só responde ao chat do Rafael (o primeiro que falou com o bot, ou TELEGRAM_CHAT_ID).
 */
@Component
public class BotTelegram {

    static final String AJUDA = """
            Oi! Eu sou o bot do seu Radar de Vagas.

            • Nos avisos de vagas novas, use os botões: ✅ Candidatei, 🗑 Descartar ou 📄 Currículo (mando o PDF \
            feito para a vaga).
            • Viu uma vaga em outro lugar? Encaminhe a mensagem ou mande o link (com o texto da vaga, se for do \
            LinkedIn ou Indeed). Ela entra no Radar já classificada.
            • /link mostra o endereço para abrir o Radar fora de casa (e liga o túnel se estiver desligado).
            • /desligar_link desliga o túnel que eu liguei.""";

    private static final Logger log = LoggerFactory.getLogger(BotTelegram.class);
    private static final Pattern LINK = Pattern.compile("https?://[^\\s<>\"')\\]]+");
    private static final Pattern TELEGRAM = Pattern.compile("https?://(t\\.me|telegram\\.me)/.*");
    /** Mensagem mandada com o PC desligado ainda é respondida ao ligar, se tiver menos de 12 horas. */
    private static final Duration VALIDADE = Duration.ofHours(12);

    private final TelegramApi api;
    private final VagaRepository repo;
    private final Etapas etapas;
    private final ColetaService coleta;
    private final ImportadorManual importador;
    private final PreparoService preparo;
    private final PerfilService perfis;
    private final Cartoes cartoes;
    private final Tunel tunel;
    private final boolean ligado;
    private volatile boolean rodando;
    private Thread thread;
    private long offset;

    public BotTelegram(TelegramApi api, VagaRepository repo, Etapas etapas, ColetaService coleta,
            ImportadorManual importador, PreparoService preparo, PerfilService perfis, Cartoes cartoes, Tunel tunel,
            @Value("${radar.telegram-bot:true}") boolean ligado) {
        this.api = api;
        this.repo = repo;
        this.etapas = etapas;
        this.coleta = coleta;
        this.importador = importador;
        this.preparo = preparo;
        this.perfis = perfis;
        this.cartoes = cartoes;
        this.tunel = tunel;
        this.ligado = ligado;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void iniciar() {
        if (!ligado) {
            return;
        }
        rodando = true;
        thread = new Thread(this::ouvir, "telegram-bot");
        thread.setDaemon(true);
        thread.start();
    }

    @PreDestroy
    public void parar() {
        rodando = false;
        if (thread != null) {
            thread.interrupt();
        }
    }

    /** Espera mensagens e cliques; sem token no .env, confere de novo a cada minuto. */
    private void ouvir() {
        while (rodando) {
            try {
                if (!api.ligado()) {
                    Thread.sleep(60_000);
                    continue;
                }
                for (JsonNode u : api.atualizacoes(offset, 20)) {
                    offset = Math.max(offset, u.path("update_id").asLong() + 1);
                    try {
                        tratar(u);
                    } catch (InterruptedException e) {
                        throw e;
                    } catch (Exception e) {
                        log.warn("Bot do Telegram: não consegui tratar uma mensagem: {}", e.getMessage());
                    }
                }
            } catch (InterruptedException e) {
                return;
            } catch (Exception e) {
                log.warn("Bot do Telegram: {}", e.getMessage());
                try {
                    Thread.sleep(30_000);
                } catch (InterruptedException ie) {
                    return;
                }
            }
        }
    }

    void tratar(JsonNode u) throws Exception {
        if (u.has("callback_query")) {
            botao(u.path("callback_query"));
        } else if (u.has("message")) {
            mensagem(u.path("message"));
        }
    }

    // ---------- mensagens ----------

    private void mensagem(JsonNode m) throws Exception {
        JsonNode chat = m.path("chat");
        if (!"private".equals(chat.path("type").asString(""))) {
            return;
        }
        if (Instant.ofEpochSecond(m.path("date").asLong()).isBefore(Instant.now().minus(VALIDADE))) {
            return;
        }
        String chatId = chat.path("id").asString();
        if (api.chat() == null) {
            api.guardarChat(chatId); // a primeira pessoa a falar com o bot é o dono
        }
        if (!chatId.equals(api.chat())) {
            return; // bot pessoal: outras pessoas não mexem no seu Radar
        }
        String texto = m.has("text") ? m.path("text").asString("") : m.path("caption").asString("");
        if (texto.startsWith("/")) {
            comando(texto.split("\\s+")[0].replaceAll("@.*", "").toLowerCase());
        } else {
            importar(m, texto);
        }
    }

    private void comando(String c) throws Exception {
        switch (c) {
            case "/link" -> {
                Optional<String> atual = tunel.endereco();
                if (atual.isPresent()) {
                    api.mensagem("🔗 Seu Radar fora de casa:\n" + atual.get()
                            + "\n\nUsuário: qualquer um. Senha: a RADAR_SENHA do .env.", null);
                    return;
                }
                api.mensagem("O túnel estava desligado. Ligando, leva uns 15 segundos…", null);
                try {
                    api.mensagem("🔗 Seu Radar fora de casa:\n" + tunel.ligar()
                            + "\n\nUsuário: qualquer um. Senha: a RADAR_SENHA do .env.", null);
                } catch (java.io.IOException e) {
                    api.mensagem("Não consegui ligar o túnel: " + html(e.getMessage()), null);
                }
            }
            case "/desligar_link" -> api.mensagem(tunel.desligar() ? "Túnel desligado."
                    : "Não há túnel ligado por mim. Se você abriu um no terminal, feche por lá.", null);
            default -> api.mensagem(html(AJUDA), null);
        }
    }

    /** Vaga encaminhada de um grupo, ou link (com ou sem o texto) colado na conversa. */
    private void importar(JsonNode m, String texto) throws Exception {
        List<String> links = links(m, texto);
        String externo = links.stream().filter(l -> !TELEGRAM.matcher(l).matches()).findFirst().orElse(null);
        String semLinks = LINK.matcher(texto).replaceAll("").strip();
        if (externo == null && semLinks.length() < 80) {
            api.mensagem(html(AJUDA), null);
            return;
        }
        Vaga bruta;
        try {
            bruta = semLinks.length() < 80 ? importador.importar(externo, null)
                    : importador.importar(externo != null ? externo : origem(m), texto);
        } catch (BloqueadoException e) {
            api.mensagem("🔒 Esse site não deixa ler a vaga sem login. Abra a vaga, copie o texto todo e me mande "
                    + "junto com o link.", null);
            return;
        }
        Vaga v = coleta.importar(bruta);
        String cabeca = v.id().equals(bruta.id()) ? "📥 <b>Guardei no Radar</b>"
                : "📥 <b>Essa vaga já estava no Radar</b> (veio de " + html(v.fonte()) + ")";
        api.mensagem(cabeca + "\n\n" + cartoes.texto(v), Cartoes.botoes(v, null));
    }

    /** Links das entidades da mensagem (inclusive os escondidos atrás de texto) e os que aparecem no texto. */
    static List<String> links(JsonNode m, String texto) {
        List<String> out = new ArrayList<>();
        for (String campo : List.of("entities", "caption_entities")) {
            for (JsonNode e : m.path(campo)) {
                if ("text_link".equals(e.path("type").asString(""))) {
                    out.add(e.path("url").asString());
                }
            }
        }
        Matcher l = LINK.matcher(texto);
        while (l.find()) {
            out.add(l.group());
        }
        return out;
    }

    /** O link do post original, quando veio encaminhado de um canal ou grupo público. */
    static String origem(JsonNode m) {
        JsonNode o = m.path("forward_origin");
        String usuario = o.path("chat").path("username").asString("");
        long id = o.path("message_id").asLong(0);
        return usuario.isEmpty() || id == 0 ? null : "https://t.me/" + usuario + "/" + id;
    }

    // ---------- botões ----------

    private void botao(JsonNode q) throws Exception {
        String chat = q.path("message").path("chat").path("id").asString();
        long mensagem = q.path("message").path("message_id").asLong();
        String clique = q.path("id").asString();
        if (!chat.equals(api.chat())) {
            api.responderBotao(clique, "Este bot é pessoal.");
            return;
        }
        String[] p = q.path("data").asString("").split(":");
        if (p.length < 2) {
            api.responderBotao(clique, "Botão antigo, não sei o que fazer com ele.");
            return;
        }
        Optional<Vaga> achada = repo.buscar(p[1]);
        if (achada.isEmpty()) {
            api.responderBotao(clique, "Essa vaga não está mais no Radar.");
            return;
        }
        Vaga v = achada.get();
        switch (p[0]) {
            case "c" -> mudar(clique, chat, mensagem, v, Status.CANDIDATADO, "Marquei: Candidatei");
            case "d" -> mudar(clique, chat, mensagem, v, Status.DESCARTADA, "Descartada");
            case "t" -> mudar(clique, chat, mensagem, v, Status.TESTE, "Marquei: Teste técnico");
            case "e" -> mudar(clique, chat, mensagem, v, Status.ENTREVISTA, "Marquei: Entrevista. Já te mando uma cola.");
            case "o" -> mudar(clique, chat, mensagem, v, Status.PROPOSTA, "Marquei: Proposta 🎉");
            case "r" -> mudar(clique, chat, mensagem, v, Status.RECUSADO, "Marquei: Recusado");
            case "u" -> {
                Status anterior = p.length > 2 ? Status.valueOf(p[2]) : Status.NOVA;
                Vaga volta = etapas.desfazer(v.id(), anterior);
                api.responderBotao(clique, "Desfeito");
                api.editar(chat, mensagem, cartoes.texto(volta), Cartoes.botoes(volta, null));
            }
            case "s" -> {
                repo.registrarLembrete(v.id(), Lembretes.SILENCIAR, Instant.now());
                api.responderBotao(clique, "Não lembro mais desta vaga.");
                api.editar(chat, mensagem, cartoes.texto(v), Cartoes.botoes(v, null));
            }
            case "p" -> {
                api.responderBotao(clique, "Montando o currículo…");
                PreparoService.Preparo pr = preparo.preparar(v.id());
                api.arquivo(Path.of(pr.pdf()), "Currículo para " + v.titulo()
                        + (v.empresa() == null || v.empresa().isBlank() ? "" : " na " + v.empresa()));
            }
            default -> api.responderBotao(clique, "Botão antigo, não sei o que fazer com ele.");
        }
    }

    private void mudar(String clique, String chat, long mensagem, Vaga v, Status novo, String aviso) throws Exception {
        Status anterior = v.status();
        Vaga mudada = etapas.mudar(v.id(), novo);
        api.responderBotao(clique, aviso);
        api.editar(chat, mensagem, cartoes.texto(mudada), Cartoes.botoes(mudada, anterior));
    }

    /** Ao marcar Entrevista (pela tela ou aqui), manda a cola da entrevista. */
    @Async
    @EventListener
    public void etapaMudou(Etapas.Mudou m) {
        if (m.vaga().status() != Status.ENTREVISTA || !api.ligado() || api.chat() == null) {
            return;
        }
        try {
            var resumo = ResumoEntrevista.montar(perfis.atual(), m.vaga());
            api.mensagem(ResumoEntrevista.telegram(m.vaga(), resumo), null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("Cola da entrevista não foi enviada: {}", e.getMessage());
        }
    }
}
