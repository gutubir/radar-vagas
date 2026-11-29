package dev.gutubir.radar.coleta;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Aviso no canto da tela do Windows depois da coleta automática, quando chegou vaga que combina.
 * Usa o PowerShell do próprio Windows: nada para instalar.
 */
@Component
public class NotificacaoWindows {

    private static final Logger log = LoggerFactory.getLogger(NotificacaoWindows.class);
    private static final String APP_POWERSHELL =
            "{1AC14E77-02E7-4E5D-B744-2EB1AE5198B7}\\WindowsPowerShell\\v1.0\\powershell.exe";

    private final Path dados;

    public NotificacaoWindows(@Value("${radar.home:.}") String home) {
        this.dados = Path.of(home, "dados");
    }

    /** Título e texto do aviso; null quando não há o que avisar. */
    static String[] mensagem(ResultadoColeta r, boolean radarAberto) {
        if (r == null || r.combinam() == 0) {
            return null;
        }
        String titulo = r.combinam() == 1 ? "1 vaga nova combina com você"
                : r.combinam() + " vagas novas combinam com você";
        int outras = r.novas() - r.combinam();
        String texto = (outras > 0 ? "E mais " + outras + (outras == 1 ? " vaga nova. " : " vagas novas. ") : "")
                + (radarAberto ? "Clique para abrir o Radar de Vagas." : "Abra o Radar de Vagas para ver.");
        return new String[] {titulo, texto};
    }

    /** @param radarAberto com o Radar no ar, clicar no aviso abre a tela. */
    public void avisar(ResultadoColeta r, boolean radarAberto) {
        String[] m = mensagem(r, radarAberto);
        if (m == null || !System.getProperty("os.name", "").toLowerCase().contains("win")) {
            return;
        }
        try {
            Files.createDirectories(dados);
            Path script = dados.resolve("notificar.ps1");
            // BOM: o PowerShell 5 só lê acentos de arquivo UTF-8 com BOM
            Files.writeString(script, "﻿" + script(m[0], m[1], radarAberto ? "http://localhost:8080" : null),
                    StandardCharsets.UTF_8);
            Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-ExecutionPolicy", "Bypass",
                    "-WindowStyle", "Hidden", "-File", script.toString()).redirectErrorStream(true).start();
            if (!p.waitFor(30, TimeUnit.SECONDS)) {
                p.destroy();
            }
        } catch (Exception e) {
            log.warn("Não consegui mostrar a notificação do Windows", e);
        }
    }

    static String script(String titulo, String texto, String link) {
        String abrir = link == null ? "" : " activationType=\"protocol\" launch=\"" + link + "\"";
        return """
                [Windows.UI.Notifications.ToastNotificationManager, Windows.UI.Notifications, ContentType = WindowsRuntime] | Out-Null
                [Windows.Data.Xml.Dom.XmlDocument, Windows.Data.Xml.Dom.XmlDocument, ContentType = WindowsRuntime] | Out-Null
                $titulo = [System.Security.SecurityElement]::Escape('%s')
                $texto = [System.Security.SecurityElement]::Escape('%s')
                $xml = "<toast%s><visual><binding template=`"ToastGeneric`"><text>$titulo</text><text>$texto</text></binding></visual></toast>"
                $doc = New-Object Windows.Data.Xml.Dom.XmlDocument
                $doc.LoadXml($xml)
                $toast = New-Object Windows.UI.Notifications.ToastNotification $doc
                [Windows.UI.Notifications.ToastNotificationManager]::CreateToastNotifier('%s').Show($toast)
                """.formatted(aspas(titulo), aspas(texto), abrir.replace("\"", "`\""), APP_POWERSHELL);
    }

    private static String aspas(String s) {
        return s.replace("'", "''");
    }
}
