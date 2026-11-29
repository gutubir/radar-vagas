package dev.gutubir.radar.coleta;

import dev.gutubir.radar.vaga.Vaga;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * InHire: cada empresa tem a própria página de vagas (empresa.inhire.app/vagas), sem portal geral. O Radar lê as
 * empresas listadas em empresas-inhire.txt pela API pública que a própria página usa (a empresa vai no cabeçalho
 * X-Tenant). A lista não traz a descrição: só busca o detalhe das vagas que o título e o local não descartam.
 */
@Component
public class InHireFonte implements FonteVagas {

    static final String API = "https://api.inhire.app/job-posts/public/pages";
    static final String ARQUIVO = "empresas-inhire.txt";
    static final List<String> PADRAO = List.of("db1");

    /** GET na API do InHire em nome de uma empresa. Trocado nos testes. */
    @FunctionalInterface
    interface Http {
        String get(URI uri, String empresa) throws IOException, InterruptedException;
    }

    /** Uma linha da lista de vagas da empresa, antes de buscar o detalhe. */
    record Anuncio(String tenant, String empresa, String jobId, String titulo, String modelo, String cidade, String uf,
            boolean brasil) {
        Vaga comoVaga() {
            return Vaga.nova("inhire", titulo, empresa, cidade, uf, modelo, url(tenant, jobId), "", null);
        }
    }

    private static final Logger log = LoggerFactory.getLogger(InHireFonte.class);
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final Pattern NOME = Pattern.compile("[a-z0-9-]+");
    private static final Pattern LINK = Pattern.compile("(?:https?://)?([a-z0-9-]+)\\.inhire\\.app\\b.*");

    private final Path arquivo;
    private final FiltroVagas filtro;
    private final Http http;

    @Autowired
    public InHireFonte(@Value("${radar.home}") String home, FiltroVagas filtro) {
        this(home, filtro, padrao());
    }

    InHireFonte(String home, FiltroVagas filtro, Http http) {
        this.arquivo = Path.of(home, ARQUIVO);
        this.filtro = filtro;
        this.http = http;
    }

    private static Http padrao() {
        HttpJson json = new HttpJson();
        return (uri, empresa) -> json.get(uri, "InHire (" + empresa + ")", Map.of("X-Tenant", empresa));
    }

    @Override
    public String nome() {
        return "inhire";
    }

    @Override
    public List<Vaga> buscar() throws IOException, InterruptedException {
        Map<String, Vaga> porId = new LinkedHashMap<>();
        List<String> erros = new ArrayList<>();
        List<String> empresas = empresas();
        for (String empresa : empresas) {
            try {
                for (Anuncio a : anuncios(http.get(URI.create(API), empresa), empresa)) {
                    if (!a.brasil() || filtro.descartaPeloAnuncio(a.comoVaga())) {
                        continue;
                    }
                    Thread.sleep(300);
                    Vaga v = converter(http.get(URI.create(API + "/" + a.jobId()), empresa), empresa);
                    porId.putIfAbsent(v.id(), v);
                }
            } catch (IOException | RuntimeException e) {
                log.warn("InHire: {} falhou: {}", empresa, e.getMessage());
                erros.add(empresa + " (" + e.getMessage() + ")");
            }
        }
        if (!erros.isEmpty() && erros.size() == empresas.size()) {
            throw new IOException("Nenhuma empresa do InHire respondeu: " + String.join(", ", erros));
        }
        return new ArrayList<>(porId.values());
    }

    /** As empresas de empresas-inhire.txt (ou a DB1, se o arquivo não existir). */
    List<String> empresas() {
        if (!Files.exists(arquivo)) {
            return PADRAO;
        }
        try {
            return empresas(Files.readString(arquivo, StandardCharsets.UTF_8));
        } catch (IOException e) {
            log.warn("InHire: não consegui ler {}: {}", arquivo, e.getMessage());
            return PADRAO;
        }
    }

    /** Uma empresa por linha: o nome que vem antes de ".inhire.app" ou o link da página de vagas. # = comentário. */
    static List<String> empresas(String texto) {
        var out = new LinkedHashSet<String>();
        for (String linha : texto.split("\\R")) {
            String l = linha.replaceAll("#.*", "").strip().toLowerCase(Locale.ROOT);
            var link = LINK.matcher(l);
            if (link.matches()) {
                l = link.group(1);
            }
            if (NOME.matcher(l).matches()) {
                out.add(l);
            }
        }
        return List.copyOf(out);
    }

    static List<Anuncio> anuncios(String json, String empresa) {
        JsonNode raiz = JSON.readTree(json);
        String nomeEmpresa = texto(raiz, "tenantName");
        List<Anuncio> out = new ArrayList<>();
        for (JsonNode j : raiz.path("jobsPage")) {
            String jobId = texto(j, "jobId");
            String titulo = texto(j, "displayName");
            if (jobId.isEmpty() || titulo.isEmpty() || !"published".equals(texto(j, "status"))) {
                continue;
            }
            String[] local = texto(j, "location").split("\\s*,\\s*");
            boolean brasil = local[local.length - 1].equalsIgnoreCase("BR");
            String cidade = local.length >= 3 ? local[0] : "";
            String uf = local.length >= 3 ? local[1] : "";
            out.add(new Anuncio(empresa, nomeEmpresa.isEmpty() ? empresa : nomeEmpresa, jobId, titulo,
                    modelo(texto(j, "workplaceType")), cidade, uf, brasil));
        }
        return out;
    }

    static Vaga converter(String json, String empresa) {
        JsonNode j = JSON.readTree(json);
        String[] local = texto(j, "location").split("\\s*,\\s*");
        String cidade = local.length >= 3 ? local[0] : "";
        String uf = local.length >= 3 ? local[1] : "";
        String nomeEmpresa = texto(j, "tenantName");
        Instant publicada = data(texto(j, "lastPublishedAt"));
        if (publicada == null) {
            publicada = data(texto(j, "publishedAt"));
        }
        return Vaga.nova("inhire", texto(j, "displayName"), nomeEmpresa.isEmpty() ? empresa : nomeEmpresa, cidade, uf,
                modelo(texto(j, "workplaceType")), url(empresa, texto(j, "jobId")),
                Textos.htmlParaTexto(texto(j, "description")), publicada);
    }

    static String url(String empresa, String jobId) {
        return "https://" + empresa + ".inhire.app/vagas/" + jobId;
    }

    private static String modelo(String workplaceType) {
        return switch (workplaceType.toLowerCase(Locale.ROOT)) {
            case "remote" -> "remoto";
            case "hybrid" -> "hibrido";
            default -> "presencial";
        };
    }

    private static Instant data(String texto) {
        try {
            return texto.isEmpty() ? null : Instant.parse(texto);
        } catch (Exception e) {
            return null;
        }
    }

    private static String texto(JsonNode j, String campo) {
        JsonNode n = j.path(campo);
        return n.isMissingNode() || n.isNull() ? "" : n.asString().strip();
    }
}
