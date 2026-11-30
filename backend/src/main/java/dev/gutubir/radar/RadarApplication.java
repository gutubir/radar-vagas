package dev.gutubir.radar;

import dev.gutubir.radar.coleta.ColetaService;
import dev.gutubir.radar.coleta.ResultadoColeta;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Sem argumentos: abre a tela em http://localhost:8080.
 * Com {@code --coletar}: só coleta e sai (para o Agendador de Tarefas do Windows).
 */
@SpringBootApplication
@EnableScheduling
@EnableAsync
public class RadarApplication {

    public static void main(String[] args) throws IOException {
        String home = definirHome();
        Files.createDirectories(Path.of(home, "dados"));

        if (Arrays.asList(args).contains("--coletar")) {
            SpringApplication app = new SpringApplication(RadarApplication.class);
            app.setWebApplicationType(WebApplicationType.NONE);
            app.setDefaultProperties(java.util.Map.of("radar.coleta-ao-abrir", "false"));
            try (ConfigurableApplicationContext ctx = app.run(args)) {
                ResultadoColeta r = ctx.getBean(ColetaService.class).coletar();
                ctx.getBean(dev.gutubir.radar.coleta.NotificacaoWindows.class).avisar(r, false);
                ctx.getBean(dev.gutubir.radar.coleta.NotificacaoCelular.class).avisar(r);
                System.out.println("Coleta concluída: " + r.novas() + " vagas novas. Erros: " + r.erros());
            }
            return;
        }
        SpringApplication.run(RadarApplication.class, args);
    }

    /** Pasta do projeto: RADAR_HOME, ou a pasta atual se tiver perfil.yaml, ou a de cima (rodando de backend/). */
    static String definirHome() {
        String home = System.getenv("RADAR_HOME");
        if (home == null || home.isBlank()) {
            boolean naRaiz = Files.exists(Path.of("perfil.yaml")) || Files.exists(Path.of("perfil.exemplo.yaml"));
            home = naRaiz ? "." : "..";
        }
        String abs = Path.of(home).toAbsolutePath().normalize().toString();
        System.setProperty("radar.home", abs);
        return abs;
    }
}
