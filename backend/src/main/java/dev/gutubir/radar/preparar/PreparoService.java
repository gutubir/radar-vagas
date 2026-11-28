package dev.gutubir.radar.preparar;

import dev.gutubir.radar.coleta.Textos;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.perfil.PerfilService;
import dev.gutubir.radar.vaga.Status;
import dev.gutubir.radar.vaga.Vaga;
import dev.gutubir.radar.vaga.VagaRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Gera e guarda tudo de uma candidatura em dados/candidaturas/&lt;empresa&gt;-&lt;id&gt;/. */
@Service
public class PreparoService {

    public record Preparo(String vagaId, String pasta, String pdf, List<Resposta> respostas, List<String> avisos,
            boolean usouIa) {}

    private final VagaRepository repo;
    private final PerfilService perfis;
    private final MontadorCurriculo montador;
    private final RenderizadorPdf renderizador;
    private final EscritorRespostas escritor;
    private final Path base;

    public PreparoService(VagaRepository repo, PerfilService perfis, MontadorCurriculo montador,
            RenderizadorPdf renderizador, EscritorRespostas escritor, @Value("${radar.home}") String home) {
        this.repo = repo;
        this.perfis = perfis;
        this.montador = montador;
        this.renderizador = renderizador;
        this.escritor = escritor;
        this.base = Path.of(home, "dados", "candidaturas");
    }

    public Preparo preparar(String vagaId) {
        Vaga vaga = vaga(vagaId);
        Perfil perfil = perfis.atual();
        CurriculoAdaptado cv = montador.montar(perfil, vaga);
        List<Resposta> respostas = escritor.padrao(perfil, vaga);
        List<String> avisos = new ArrayList<>(cv.avisos());
        respostas.forEach(r -> r.avisos().forEach(a -> avisos.add(r.pergunta() + " — " + a)));

        Path pasta = pasta(vaga);
        Path pdf = pasta.resolve(nomePdf(perfil, vaga));
        try {
            Files.createDirectories(pasta);
            Files.write(pdf, renderizador.gerar(cv));
            Preparo p = new Preparo(vaga.id(), pasta.toAbsolutePath().toString(), pdf.toAbsolutePath().toString(),
                    respostas, avisos, cv.usouIa());
            Files.writeString(pasta.resolve("preparo.json"), JsonDaIa.escrever(p), StandardCharsets.UTF_8);
            if (vaga.status() == Status.NOVA) {
                repo.atualizar(vaga.comStatus(Status.PREPARADA));
            }
            return p;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public Optional<Preparo> carregar(String vagaId) {
        Path json = pasta(vaga(vagaId)).resolve("preparo.json");
        if (!Files.exists(json)) {
            return Optional.empty();
        }
        try {
            return Optional.of(JsonDaIa.converter(Files.readString(json, StandardCharsets.UTF_8), Preparo.class));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Resposta para uma pergunta colada; fica guardada junto do preparo, se houver. */
    public Resposta perguntar(String vagaId, String pergunta) {
        Vaga vaga = vaga(vagaId);
        Resposta r = escritor.responder(perfis.atual(), vaga, pergunta);
        carregar(vagaId).ifPresent(p -> {
            List<Resposta> todas = new ArrayList<>(p.respostas());
            todas.add(r);
            Preparo novo = new Preparo(p.vagaId(), p.pasta(), p.pdf(), todas, p.avisos(), p.usouIa());
            try {
                Files.writeString(Path.of(p.pasta(), "preparo.json"), JsonDaIa.escrever(novo), StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        return r;
    }

    public Path pdf(String vagaId) {
        return carregar(vagaId).map(p -> Path.of(p.pdf()))
                .orElseThrow(() -> new NoSuchElementException("Candidatura ainda não preparada"));
    }

    private Vaga vaga(String id) {
        return repo.buscar(id).orElseThrow(() -> new NoSuchElementException("Vaga não encontrada: " + id));
    }

    private Path pasta(Vaga v) {
        return base.resolve(slug(v.empresa()) + "-" + v.id());
    }

    static String nomePdf(Perfil perfil, Vaga v) {
        String nome = perfil.contato() == null ? "Curriculo" : perfil.contato().nome();
        String empresa = v.empresa() == null || v.empresa().isBlank() ? "" : " - " + v.empresa();
        // só letras, números e pontuação simples: emoji e símbolos atrapalham ao anexar o arquivo
        String limpo = ("Curriculo " + nome + empresa).replaceAll("[^\\p{L}\\p{N} .,()&-]", "")
                .replaceAll("\\s+", " ").strip();
        return limpo + ".pdf";
    }

    static String slug(String s) {
        String t = Textos.normalizar(s).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return t.isEmpty() ? "vaga" : t.length() > 40 ? t.substring(0, 40) : t;
    }
}
