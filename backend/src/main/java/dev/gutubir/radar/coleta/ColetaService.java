package dev.gutubir.radar.coleta;

import dev.gutubir.radar.match.Classificacao;
import dev.gutubir.radar.match.Classificador;
import dev.gutubir.radar.perfil.PerfilService;
import dev.gutubir.radar.tech.ExtratorTech;
import dev.gutubir.radar.tech.Requisitos;
import dev.gutubir.radar.vaga.Trilha;
import dev.gutubir.radar.vaga.Vaga;
import dev.gutubir.radar.vaga.VagaRepository;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
public class ColetaService {

    private static final Logger log = LoggerFactory.getLogger(ColetaService.class);

    private final List<FonteVagas> fontes;
    private final FiltroVagas filtro;
    private final ExtratorTech extrator;
    private final Classificador classificador;
    private final VagaRepository repo;
    private final PerfilService perfil;
    private volatile ResultadoColeta ultima;
    private volatile boolean emAndamento;

    public ColetaService(List<FonteVagas> fontes, FiltroVagas filtro, ExtratorTech extrator,
            Classificador classificador, VagaRepository repo, PerfilService perfil) {
        this.fontes = fontes;
        this.filtro = filtro;
        this.extrator = extrator;
        this.classificador = classificador;
        this.repo = repo;
        this.perfil = perfil;
    }

    /** Busca em todas as fontes; uma fonte com erro não impede as outras. */
    public synchronized ResultadoColeta coletar() {
        emAndamento = true;
        try {
            return coletarTodas();
        } finally {
            emAndamento = false;
        }
    }

    /** A tela mostra "Buscando…" mesmo quando a busca começou sozinha (ao abrir o Radar ou às 8h). */
    public boolean emAndamento() {
        return emAndamento;
    }

    private ResultadoColeta coletarTodas() {
        int novas = 0;
        int combinam = 0;
        Map<String, Integer> encontradas = new LinkedHashMap<>();
        Map<String, String> erros = new LinkedHashMap<>();
        List<Vaga> vagasNovas = new java.util.ArrayList<>();
        for (FonteVagas fonte : fontes) {
            if (!fonte.ativa()) {
                continue;
            }
            try {
                List<Vaga> vagas = fonte.buscar();
                int aceitas = 0;
                for (Vaga v : vagas) {
                    if (!filtro.aceita(v)) {
                        continue;
                    }
                    aceitas++;
                    Vaga classificada = classificar(filtro.gringa(v) ? v.comModelo("exterior") : v);
                    if (repo.salvarSeNova(classificada)) {
                        novas++;
                        vagasNovas.add(classificada);
                        if (classificada.faixa() == dev.gutubir.radar.vaga.Faixa.COMBINA
                                && Trilha.de(classificada) == Trilha.DEV) {
                            combinam++;
                        }
                    }
                }
                encontradas.put(fonte.nome(), aceitas);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                erros.put(fonte.nome(), "interrompido");
            } catch (Exception e) {
                log.warn("Fonte {} falhou", fonte.nome(), e);
                erros.put(fonte.nome(), e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
        }
        ultima = new ResultadoColeta(Instant.now(), novas, combinam, encontradas, erros, vagasNovas);
        log.info("Coleta: {} novas ({} combinam), por fonte {}, erros {}", novas, combinam, encontradas, erros);
        return ultima;
    }

    public Vaga classificar(Vaga v) {
        Requisitos req = extrator.extrair(v.titulo() + "\n" + v.descricao());
        Classificacao c = classificador.classificar(req, perfil.atual());
        return v.comClassificacao(req.obrigatorias(), req.desejaveis(), c.faixa(), c.faltando());
    }

    /**
     * Vaga trazida pelo Rafael (colada na tela ou mandada ao bot): não passa pelo filtro (ele escolheu), mas é
     * classificada. Se a mesma vaga já veio de outro site, devolve a que já existe; se já existia, atualiza o texto
     * e mantém a situação.
     */
    public Vaga importar(Vaga bruta) {
        Vaga v = classificar(bruta);
        if (repo.buscar(v.id()).isEmpty()) {
            var igual = repo.parecida(v);
            if (igual.isPresent()) {
                return igual.get();
            }
        }
        if (!repo.salvarSeNova(v)) {
            Vaga existente = repo.buscar(v.id()).orElseThrow();
            repo.atualizar(v.comStatus(existente.status()));
        }
        return repo.buscar(v.id()).orElseThrow();
    }

    /** Depois de editar o perfil, as faixas mudam: recalcula tudo. */
    public int reclassificarTodas() {
        List<Vaga> todas = repo.listar();
        todas.forEach(v -> repo.atualizar(classificar(v)));
        return todas.size();
    }

    public ResultadoColeta ultima() {
        return ultima;
    }
}
