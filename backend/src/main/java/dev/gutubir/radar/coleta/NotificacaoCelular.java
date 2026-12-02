package dev.gutubir.radar.coleta;

import dev.gutubir.radar.Segredos;
import dev.gutubir.radar.telegram.Cartoes;
import dev.gutubir.radar.telegram.TelegramApi;
import dev.gutubir.radar.vaga.Faixa;
import dev.gutubir.radar.vaga.Trilha;
import dev.gutubir.radar.vaga.Vaga;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Aviso no celular depois da coleta automática: as vagas novas que combinam ou estão quase lá, pelo Telegram e/ou
 * por um webhook do Discord. Cada canal só liga com a chave no .env (TELEGRAM_BOT_TOKEN, DISCORD_WEBHOOK_URL).
 * No Telegram cada vaga vem numa mensagem com botões (Candidatei, Descartar, Currículo), tratados pelo BotTelegram.
 */
@Component
public class NotificacaoCelular {

    /** Vagas por aviso: o Discord aceita até 10 cartões; o resto vira "e mais N no Radar". */
    static final int MAXIMO = 10;

    /** POST de JSON. Trocado nos testes. */
    @FunctionalInterface
    interface Http {
        String post(URI uri, String json) throws IOException, InterruptedException;
    }

    private static final Logger log = LoggerFactory.getLogger(NotificacaoCelular.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Path env;
    private final TelegramApi telegram;
    private final Cartoes cartoes;
    private final Http http;

    @Autowired
    public NotificacaoCelular(@Value("${radar.home:.}") String home, TelegramApi telegram, Cartoes cartoes) {
        this(home, telegram, cartoes, TelegramApi.padrao()::post);
    }

    NotificacaoCelular(String home, TelegramApi telegram, Cartoes cartoes, Http http) {
        this.env = Path.of(home, ".env");
        this.telegram = telegram;
        this.cartoes = cartoes;
        this.http = http;
    }

    /** Combina primeiro, depois quase lá; as de fora não avisam. Vaga da trilha DevOps/Infra fica só na tela. */
    public static List<Vaga> escolher(List<Vaga> novas) {
        return novas.stream().filter(v -> Trilha.de(v) == Trilha.DEV)
                .filter(v -> v.faixa() == Faixa.COMBINA || v.faixa() == Faixa.PARCIAL)
                .sorted(Comparator.comparing(v -> v.faixa() == Faixa.COMBINA ? 0 : 1)).toList();
    }

    /** Depois da coleta automática. Erro de envio só vai para o log: nunca derruba a coleta. */
    public void avisar(ResultadoColeta r) {
        if (r == null) {
            return;
        }
        List<Vaga> vagas = escolher(r.vagasNovas());
        if (!vagas.isEmpty()) {
            enviar(vagas, false);
        }
    }

    /** Envia para cada canal configurado; devolve canal -> "ok" ou o erro. Vazio = nenhum canal no .env. */
    public Map<String, String> enviar(List<Vaga> vagas, boolean teste) {
        Map<String, String> out = new LinkedHashMap<>();
        if (telegram.ligado()) {
            out.put("telegram", tentar(() -> telegram(vagas, teste)));
        }
        String webhook = Segredos.ler(env, "DISCORD_WEBHOOK_URL");
        if (webhook != null) {
            out.put("discord", tentar(() -> http.post(URI.create(webhook), discord(vagas, teste, cartoes))));
        }
        return out;
    }

    private interface Envio {
        void rodar() throws Exception;
    }

    private String tentar(Envio e) {
        try {
            e.rodar();
            return "ok";
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return "interrompido";
        } catch (Exception ex) {
            log.warn("Aviso no celular falhou: {}", ex.getMessage());
            return ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage();
        }
    }

    /** Um título com a contagem e depois uma mensagem por vaga, cada uma com seus botões. */
    private void telegram(List<Vaga> vagas, boolean teste) throws Exception {
        List<Vaga> daqui = vagas.stream().filter(v -> !gringa(v)).toList();
        List<Vaga> gringas = vagas.stream().filter(NotificacaoCelular::gringa).toList();
        if (!daqui.isEmpty()) {
            telegram.mensagem(cabecalho(daqui, teste), null);
            for (Vaga v : daqui.subList(0, Math.min(MAXIMO, daqui.size()))) {
                telegram.mensagem(cartoes.texto(v), Cartoes.botoes(v, null));
            }
        }
        if (!gringas.isEmpty()) {
            telegram.mensagem(cabecalhoGringas(gringas, teste), null);
            for (Vaga v : gringas.subList(0, Math.min(MAXIMO, gringas.size()))) {
                telegram.mensagem(cartoes.texto(v), Cartoes.botoes(v, null));
            }
        }
    }

    static boolean gringa(Vaga v) {
        return "exterior".equals(v.modelo());
    }

    /** As vagas gringas vêm num bloco à parte, depois das daqui. */
    static String cabecalhoGringas(List<Vaga> gringas, boolean teste) {
        String resto = gringas.size() > MAXIMO ? "\nAqui vão as " + MAXIMO + " melhores; as outras "
                + (gringas.size() - MAXIMO) + " estão no Radar, na aba Gringas." : "";
        String qtd = gringas.size() == 1 ? "1 vaga gringa nova" : gringas.size() + " vagas gringas novas";
        return (teste ? "🧪 <b>Teste do Radar de Vagas</b>\n" : "") + "🌎 <b>" + qtd + "</b> (remotas de fora, "
                + "abertas a quem mora no Brasil; quase sempre em inglês)" + resto;
    }

    static String cabecalho(List<Vaga> vagas, boolean teste) {
        String resto = vagas.size() > MAXIMO ? "\nAqui vão as " + MAXIMO + " melhores; as outras " + (vagas.size() - MAXIMO)
                + " estão no Radar." : "";
        return (teste ? "🧪 <b>Teste do Radar de Vagas</b>\n" : "") + "🔔 <b>" + titulo(vagas) + "</b>" + resto;
    }

    static String discord(List<Vaga> vagas, boolean teste, Cartoes cartoes) {
        var raiz = JSON.createObjectNode();
        String resto = vagas.size() > MAXIMO ? "\nE mais " + (vagas.size() - MAXIMO) + " no Radar." : "";
        raiz.put("content", (teste ? "🧪 Teste do Radar de Vagas\n" : "") + "🔔 **" + titulo(vagas) + "**" + resto);
        var embeds = raiz.putArray("embeds");
        for (Vaga v : vagas.subList(0, Math.min(MAXIMO, vagas.size()))) {
            boolean combina = v.faixa() == Faixa.COMBINA;
            String desc = (combina ? "✅ Combina" : "🟡 Quase lá") + "\n" + cartoes.linha(v);
            String falta = cartoes.falta(v);
            if (!falta.isEmpty()) {
                desc += "\n" + falta;
            }
            embeds.addObject().put("title", corta(v.titulo(), 250)).put("url", v.url()).put("description", desc)
                    .put("color", combina ? 0x2E9E5B : 0xE0A526);
        }
        return raiz.toString();
    }

    private static String titulo(List<Vaga> vagas) {
        return vagas.size() == 1 ? "1 vaga nova no Radar" : vagas.size() + " vagas novas no Radar";
    }

    private static String corta(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
