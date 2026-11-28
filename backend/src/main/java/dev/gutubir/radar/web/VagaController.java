package dev.gutubir.radar.web;

import dev.gutubir.radar.coleta.ColetaService;
import dev.gutubir.radar.coleta.ImportadorManual;
import dev.gutubir.radar.coleta.ResultadoColeta;
import dev.gutubir.radar.preparar.PreparoService;
import dev.gutubir.radar.preparar.Resposta;
import dev.gutubir.radar.salario.EstimadorSalario;
import dev.gutubir.radar.salario.Salario;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import dev.gutubir.radar.vaga.Status;
import dev.gutubir.radar.vaga.Vaga;
import dev.gutubir.radar.vaga.VagaRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class VagaController {

    public record ImportarPedido(String url, String texto) {}

    public record PerguntaPedido(String pergunta) {}

    public record StatusPedido(Status status) {}

    /** A vaga com a faixa salarial (informada ou estimada), calculada na hora: muda junto com as regras. */
    public record VagaComSalario(@JsonUnwrapped Vaga vaga, Salario salario) {}

    private final VagaRepository repo;
    private final ColetaService coleta;
    private final ImportadorManual importador;
    private final PreparoService preparo;
    private final EstimadorSalario salarios;

    public VagaController(VagaRepository repo, ColetaService coleta, ImportadorManual importador,
            PreparoService preparo, EstimadorSalario salarios) {
        this.salarios = salarios;
        this.repo = repo;
        this.coleta = coleta;
        this.importador = importador;
        this.preparo = preparo;
    }

    @GetMapping("/vagas")
    public List<VagaComSalario> listar() {
        return repo.listar().stream().map(this::ver).toList();
    }

    private VagaComSalario ver(Vaga v) {
        return new VagaComSalario(v, salarios.estimar(v));
    }

    @GetMapping("/vagas/{id}")
    public Map<String, Object> detalhe(@PathVariable String id) {
        Vaga v = repo.buscar(id).orElseThrow(() -> new NoSuchElementException("Vaga não encontrada"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("vaga", ver(v));
        out.put("preparo", preparo.carregar(id).orElse(null));
        return out;
    }

    @PostMapping("/coletar")
    public ResultadoColeta coletar() {
        return coleta.coletar();
    }

    @GetMapping("/coletar/ultima")
    public ResponseEntity<ResultadoColeta> ultimaColeta() {
        ResultadoColeta r = coleta.ultima();
        return r == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(r);
    }

    /** Vaga colada pelo Rafael: não passa pelo filtro (ele escolheu), mas é classificada. */
    @PostMapping("/vagas/importar")
    public VagaComSalario importar(@RequestBody ImportarPedido pedido) {
        Vaga v = coleta.classificar(importador.importar(pedido.url(), pedido.texto()));
        if (!repo.salvarSeNova(v)) {
            Vaga existente = repo.buscar(v.id()).orElseThrow();
            repo.atualizar(v.comStatus(existente.status()));
        }
        return ver(repo.buscar(v.id()).orElseThrow());
    }

    @PostMapping("/vagas/{id}/preparar")
    public PreparoService.Preparo preparar(@PathVariable String id) {
        return preparo.preparar(id);
    }

    @PostMapping("/vagas/{id}/perguntar")
    public Resposta perguntar(@PathVariable String id, @RequestBody PerguntaPedido pedido) {
        if (pedido.pergunta() == null || pedido.pergunta().isBlank()) {
            throw new IllegalArgumentException("Cole a pergunta.");
        }
        return preparo.perguntar(id, pedido.pergunta().strip());
    }

    @GetMapping("/vagas/{id}/curriculo.pdf")
    public ResponseEntity<FileSystemResource> curriculo(@PathVariable String id) {
        Path pdf = preparo.pdf(id);
        if (!Files.exists(pdf)) {
            throw new NoSuchElementException("PDF não encontrado; prepare a candidatura de novo.");
        }
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline()
                        .filename(pdf.getFileName().toString(), java.nio.charset.StandardCharsets.UTF_8).build()
                        .toString())
                .body(new FileSystemResource(pdf));
    }

    @PatchMapping("/vagas/{id}")
    public VagaComSalario mudarStatus(@PathVariable String id, @RequestBody StatusPedido pedido) {
        Vaga v = repo.buscar(id).orElseThrow(() -> new NoSuchElementException("Vaga não encontrada"));
        if (pedido.status() == null) {
            throw new IllegalArgumentException("Status inválido.");
        }
        repo.atualizar(v.comStatus(pedido.status()));
        return ver(repo.buscar(id).orElseThrow());
    }
}
