package dev.gutubir.radar.coleta;

import dev.gutubir.radar.vaga.VagaRepository;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Coleta às 8h e às 18h com o app aberto, e ao abrir o app se ainda não coletou hoje (PC desligado às 8h). Depois confere
 * quais vagas saíram do ar.
 */
@Component
public class ColetaAgendada {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");

    private final ColetaService coleta;
    private final VagaRepository repo;
    private final boolean aoAbrirLigado;
    private final NotificacaoWindows notificacao;
    private final NotificacaoCelular celular;
    private final VagasEncerradas encerradas;

    public ColetaAgendada(ColetaService coleta, VagaRepository repo, NotificacaoWindows notificacao,
            NotificacaoCelular celular, VagasEncerradas encerradas,
            @org.springframework.beans.factory.annotation.Value("${radar.coleta-ao-abrir:true}") boolean aoAbrirLigado) {
        this.coleta = coleta;
        this.repo = repo;
        this.aoAbrirLigado = aoAbrirLigado;
        this.notificacao = notificacao;
        this.celular = celular;
        this.encerradas = encerradas;
    }

    @Scheduled(cron = "0 0 8,18 * * *", zone = "America/Sao_Paulo")
    public void diaria() {
        ResultadoColeta r = coleta.coletar();
        notificacao.avisar(r, true);
        celular.avisar(r);
        encerradas.conferir();
    }

    @Async
    @EventListener(ApplicationReadyEvent.class)
    public void aoAbrir() {
        if (!aoAbrirLigado) {
            return;
        }
        Instant inicioDoDia = LocalDate.now(FUSO).atStartOfDay(FUSO).toInstant();
        if (repo.coletadasEntre(inicioDoDia, Instant.now().plusSeconds(60)).isEmpty()) {
            coleta.coletar();
        }
        encerradas.conferir();
    }
}
