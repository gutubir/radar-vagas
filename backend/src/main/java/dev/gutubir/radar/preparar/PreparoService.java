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
    private final Path curriculos;

    public PreparoService(VagaRepository repo, PerfilService perfis, MontadorCurriculo montador,
            RenderizadorPdf renderizador, EscritorRespostas escritor, @Value("${radar.home}") String home) {
        this.repo = repo;
        this.perfis = perfis;
        this.montador = montador;
        this.renderizador = renderizador;
        this.escritor = escritor;
        this.base = Path.of(home, "dados", "candidaturas");
        this.curriculos = Path.of(home, "curriculos");
    }

    public Preparo preparar(String vagaId) {
        Vaga vaga = vaga(vagaId);
        Perfil perfil = perfis.atual();
        CurriculoAdaptado cv = montador.montar(perfil, vaga);
        List<Resposta> respostas = escritor.padrao(perfil, vaga);
        List<String> avisos = new ArrayList<>(cv.avisos());
        respostas.forEach(r -> r.avisos().forEach(a -> avisos.add(r.pergunta() + " — " + a)));

        Path pasta = pasta(vaga);
        Path pdf = pasta.resolve(nomePdf(perfil));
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

    /** Sem o nome da empresa: o recrutador vê o nome do arquivo anexado. */
    static String nomePdf(Perfil perfil) {
        String nome = perfil.contato() == null || perfil.contato().nome() == null ? "" : perfil.contato().nome();
        return limpo("Curriculo " + nome) + ".pdf";
    }

    /** Subpasta em curriculos/ para você achar o arquivo certo: "Empresa - Cargo". */
    static String pastaCurriculo(Vaga v) {
        String empresa = v.empresa() == null || v.empresa().isBlank() ? "" : v.empresa() + " - ";
        String p = limpo(empresa + v.titulo());
        return p.length() > 90 ? p.substring(0, 90).strip() : p;
    }

    /** Só letras, números e pontuação simples: emoji e símbolos atrapalham ao anexar o arquivo. */
    private static String limpo(String s) {
        return s.replaceAll("[^\\p{L}\\p{N} .,()&-]", "").replaceAll("\\s+", " ").strip();
    }

    /**
     * Copia o PDF da candidatura para curriculos/&lt;Empresa - Cargo&gt;/Curriculo &lt;nome&gt;.pdf, pasta que fica
     * fora do Git. Devolve o arquivo salvo.
     */
    public Path salvarNaPasta(String vagaId) {
        Vaga vaga = vaga(vagaId);
        Path origem = pdf(vagaId);
        if (!Files.exists(origem)) {
            throw new NoSuchElementException("PDF não encontrado; prepare a candidatura de novo.");
        }
        Path destino = curriculos.resolve(pastaCurriculo(vaga)).resolve(nomePdf(perfis.atual()));
        try {
            Files.createDirectories(destino.getParent());
            Files.copy(origem, destino, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            return destino.toAbsolutePath().normalize();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static String slug(String s) {
        String t = Textos.normalizar(s).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        return t.isEmpty() ? "vaga" : t.length() > 40 ? t.substring(0, 40) : t;
    }
}
