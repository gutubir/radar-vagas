package dev.gutubir.radar.telegram;

import static dev.gutubir.radar.telegram.TelegramApi.html;

import dev.gutubir.radar.telegram.TelegramApi.Botao;
import dev.gutubir.radar.vaga.Status;
import dev.gutubir.radar.vaga.Vaga;
import dev.gutubir.radar.vaga.VagaRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Lembrete de retorno: uma candidatura parada na mesma etapa há uma semana ganha um aviso no Telegram, com botões para
 * marcar a próxima etapa. Repete a cada semana, no máximo 3 vezes por etapa, ou até clicar em "Não lembrar mais".
 */
@Component
public class Lembretes {

    static final Duration INTERVALO = Duration.ofDays(7);
    static final int MAXIMO = 3;
    static final String RETORNO = "retorno";
    static final String SILENCIAR = "silenciar";

    private static final Logger log = LoggerFactory.getLogger(Lembretes.class);

    private final VagaRepository repo;
    private final TelegramApi api;

    public Lembretes(VagaRepository repo, TelegramApi api) {
        this.repo = repo;
        this.api = api;
    }

    /** Às 10h, 15h e 19h; ao abrir o Radar também (o PC pode ter ficado desligado). */
    @Scheduled(cron = "0 0 10,15,19 * * *", zone = "America/Sao_Paulo")
    public void verificar() {
        if (!api.ligado() || api.chat() == null) {
            return;
        }
        Instant agora = Instant.now();
        Map<String, Instant> desde = repo.ultimaMudancaDeEtapa();
        for (Vaga v : pendentes(agora)) {
            long dias = Duration.between(desde.get(v.id()), agora).toDays();
            try {
                api.mensagem(texto(v, dias), botoes(v));
                repo.registrarLembrete(v.id(), RETORNO, agora);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception e) {
                log.warn("Lembrete de {} falhou: {}", v.id(), e.getMessage());
                return;
            }
        }
    }

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void aoAbrir() throws InterruptedException {
        if (!api.ligado()) {
            return;
        }
        Thread.sleep(60_000);
        verificar();
    }

    /** Candidaturas paradas há 7 dias ou mais, sem lembrete na última semana. */
    List<Vaga> pendentes(Instant agora) {
        Map<String, Instant> desde = repo.ultimaMudancaDeEtapa();
        List<Vaga> out = new ArrayList<>();
        for (Vaga v : repo.listar()) {
            Instant inicio = desde.get(v.id());
            if (!acompanha(v.status()) || inicio == null || inicio.plus(INTERVALO).isAfter(agora)) {
                continue;
            }
            var desta = repo.lembretes(v.id()).stream().filter(l -> !l.quando().isBefore(inicio)).toList();
            if (desta.stream().anyMatch(l -> l.tipo().equals(SILENCIAR))) {
                continue;
            }
            long feitos = desta.stream().filter(l -> l.tipo().equals(RETORNO)).count();
            Instant ultimo = desta.stream().map(VagaRepository.Lembrete::quando).max(Instant::compareTo)
                    .orElse(inicio);
            if (feitos < MAXIMO && !ultimo.plus(INTERVALO).isAfter(agora)) {
                out.add(v);
            }
        }
        return out;
    }

    private static boolean acompanha(Status s) {
        return s == Status.CANDIDATADO || s == Status.TESTE || s == Status.ENTREVISTA;
    }

    static String texto(Vaga v, long dias) {
        String vaga = "<b>" + html(v.titulo()) + "</b>"
                + (v.empresa() == null || v.empresa().isBlank() ? "" : " na <b>" + html(v.empresa()) + "</b>");
        String corpo = switch (v.status()) {
            case TESTE -> "Faz " + dias + " dias que você está no teste técnico de " + vaga + ". Se já entregou e não "
                    + "teve resposta, vale perguntar ao recrutador como está a avaliação.";
            case ENTREVISTA -> "Faz " + dias + " dias da etapa de entrevista de " + vaga + ". Se ainda não tiveram "
                    + "retorno, mande uma mensagem curta agradecendo a conversa e perguntando dos próximos passos.";
            default -> "Faz " + dias + " dias que você se candidatou para " + vaga + " e a situação não mudou. Vale "
                    + "mandar uma mensagem curta ao recrutador (no LinkedIn ou por e-mail) perguntando do processo.";
        };
        String link = v.url().startsWith("http") ? "\n<a href=\"" + html(v.url()) + "\">Abrir vaga</a>" : "";
        return "📬 " + corpo + "\n\nTeve novidade? Marque abaixo." + link;
    }

    static List<List<Botao>> botoes(Vaga v) {
        String id = v.id();
        Botao recusado = Botao.acao("❌ Recusado", "r:" + id);
        Botao parar = Botao.acao("🔕 Não lembrar mais", "s:" + id);
        return switch (v.status()) {
            case TESTE -> List.of(List.of(Botao.acao("🗣 Entrevista", "e:" + id), recusado), List.of(parar));
            case ENTREVISTA -> List.of(List.of(Botao.acao("🎉 Proposta", "o:" + id), recusado), List.of(parar));
            default -> List.of(List.of(Botao.acao("🧪 Teste técnico", "t:" + id), Botao.acao("🗣 Entrevista", "e:" + id)),
                    List.of(recusado, parar));
        };
    }
}
