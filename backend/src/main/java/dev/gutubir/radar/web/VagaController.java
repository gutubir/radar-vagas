package dev.gutubir.radar.web;

import dev.gutubir.radar.coleta.ColetaService;
import dev.gutubir.radar.coleta.ImportadorManual;
import dev.gutubir.radar.coleta.ResultadoColeta;
import dev.gutubir.radar.coleta.VagasEncerradas;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.preparar.ResumoEntrevista;
import dev.gutubir.radar.vaga.Etapas;
import dev.gutubir.radar.preparar.PreparoService;
import dev.gutubir.radar.preparar.Resposta;
import dev.gutubir.radar.preparar.SugestaoGupy;
import dev.gutubir.radar.perfil.PerfilService;
import dev.gutubir.radar.salario.EstimadorSalario;
import dev.gutubir.radar.salario.Salario;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import dev.gutubir.radar.vaga.Status;
import dev.gutubir.radar.vaga.Trilha;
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
    public record VagaComSalario(@JsonUnwrapped Vaga vaga, Salario salario, List<VagaRepository.OutroSite> tambemEm,
            java.time.Instant etapaDesde, List<String> estudando, String trilha) {}

    private final VagaRepository repo;
    private final ColetaService coleta;
    private final ImportadorManual importador;
    private final PreparoService preparo;
    private final EstimadorSalario salarios;
    private final SugestaoGupy gupy;
    private final PerfilService perfis;
    private final Etapas etapas;
    private final VagasEncerradas encerradas;

    public VagaController(VagaRepository repo, ColetaService coleta, ImportadorManual importador,
            PreparoService preparo, EstimadorSalario salarios, SugestaoGupy gupy, PerfilService perfis, Etapas etapas,
            VagasEncerradas encerradas) {
        this.etapas = etapas;
        this.encerradas = encerradas;
        this.salarios = salarios;
        this.gupy = gupy;
        this.perfis = perfis;
        this.repo = repo;
        this.coleta = coleta;
        this.importador = importador;
        this.preparo = preparo;
    }

    @GetMapping("/vagas")
    public List<VagaComSalario> listar() {
        var sites = repo.outrosSites();
        var desde = repo.ultimaMudancaDeEtapa();
        Perfil perfil = perfilOuNull();
        return repo.listar().stream().map(v -> ver(v, sites.get(v.id()), desde.get(v.id()), perfil)).toList();
    }

    private VagaComSalario ver(Vaga v) {
        return ver(v, repo.outrosSites().get(v.id()), repo.ultimaMudancaDeEtapa().get(v.id()), perfilOuNull());
    }

    private VagaComSalario ver(Vaga v, List<VagaRepository.OutroSite> sites, java.time.Instant etapaDesde,
            Perfil perfil) {
        return new VagaComSalario(v, salarios.estimar(v), sites == null ? List.of() : sites, etapaDesde,
                perfil == null ? List.of() : perfil.emEstudo(v.obrigatorias()), Trilha.de(v).chave());
    }

    private Perfil perfilOuNull() {
        try {
            return perfis.atual();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** A tela pergunta isto a cada meio minuto e recarrega a lista quando muda. */
    @GetMapping("/versao")
    public Map<String, Object> versao() {
        return Map.of("versao", repo.versao(), "coletando", coleta.emAndamento());
    }

    @GetMapping("/vagas/{id}")
    public Map<String, Object> detalhe(@PathVariable String id) {
        Vaga v = repo.buscar(id).orElseThrow(() -> new NoSuchElementException("Vaga não encontrada"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("vaga", ver(v));
        out.put("etapas", repo.etapas(id));
        out.put("gupy", gupy.escolher(perfis.atual().gupy(), v));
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
        return ver(coleta.importar(importador.importar(pedido.url(), pedido.texto())));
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

    /** Rascunho do e-mail de candidatura (assunto, texto e o e-mail da vaga, se houver). Nada é enviado. */
    @GetMapping("/vagas/{id}/email")
    public dev.gutubir.radar.preparar.EmailCandidatura.Email email(@PathVariable String id) {
        Vaga v = repo.buscar(id).orElseThrow(() -> new NoSuchElementException("Vaga não encontrada"));
        return dev.gutubir.radar.preparar.EmailCandidatura.montar(perfis.atual(), v);
    }

    /** Salva o PDF em curriculos/<Empresa - Cargo>/ e devolve onde ficou. */
    @PostMapping("/vagas/{id}/salvar-pdf")
    public Map<String, String> salvarPdf(@PathVariable String id) {
        Path arquivo = preparo.salvarNaPasta(id);
        return Map.of("arquivo", arquivo.toString(), "pasta", arquivo.getParent().toString());
    }

    /** Abre a pasta do currículo salvo no Explorador de Arquivos do Windows. */
    @PostMapping("/vagas/{id}/abrir-pasta")
    public ResponseEntity<Void> abrirPasta(@PathVariable String id) throws java.io.IOException {
        Path pasta = preparo.salvarNaPasta(id).getParent();
        if (System.getProperty("os.name", "").toLowerCase().contains("win")) {
            new ProcessBuilder("explorer.exe", pasta.toString()).start();
        }
        return ResponseEntity.noContent().build();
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
        return ver(etapas.mudar(id, pedido.status()));
    }

    /** Cola para a entrevista: o que a vaga pede, o que contar de você, o que revisar e perguntas para levar. */
    @GetMapping("/vagas/{id}/entrevista")
    public ResumoEntrevista.Resumo entrevista(@PathVariable String id) {
        Vaga v = repo.buscar(id).orElseThrow(() -> new NoSuchElementException("Vaga não encontrada"));
        return ResumoEntrevista.montar(perfis.atual(), v);
    }

    /** Confere agora quais vagas saíram do ar (o Radar também faz isso sozinho depois de cada coleta). */
    @PostMapping("/vagas/conferir-encerradas")
    public Map<String, Integer> conferirEncerradas() {
        return Map.of("encerradas", encerradas.conferir());
    }
}
