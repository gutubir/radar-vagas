package dev.gutubir.radar.web;

import dev.gutubir.radar.coleta.NotificacaoCelular;
import dev.gutubir.radar.vaga.Faixa;
import dev.gutubir.radar.vaga.VagaRepository;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Manda um aviso de teste para o Telegram/Discord com as 3 vagas mais recentes que combinam ou estão quase lá. */
@RestController
@RequestMapping("/api/notificacoes")
public class NotificacaoController {

    private final NotificacaoCelular celular;
    private final VagaRepository repo;

    public NotificacaoController(NotificacaoCelular celular, VagaRepository repo) {
        this.celular = celular;
        this.repo = repo;
    }

    @PostMapping("/teste")
    public ResponseEntity<Map<String, String>> teste() {
        var vagas = NotificacaoCelular.escolher(repo.listar().stream()
                .filter(v -> v.faixa() == Faixa.COMBINA || v.faixa() == Faixa.PARCIAL).limit(3).toList());
        if (vagas.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("erro", "nenhuma vaga que combina para usar no teste"));
        }
        Map<String, String> r = celular.enviar(vagas, true);
        if (r.isEmpty()) {
            return ResponseEntity.badRequest()
                    .body(Map.of("erro", "configure TELEGRAM_BOT_TOKEN ou DISCORD_WEBHOOK_URL no arquivo .env"));
        }
        return ResponseEntity.ok(r);
    }
}
