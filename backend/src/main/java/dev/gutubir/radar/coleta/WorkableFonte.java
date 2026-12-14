package dev.gutubir.radar.coleta;

import dev.gutubir.radar.vaga.Vaga;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Workable: sistema de vagas com página por empresa (apply.workable.com/empresa). O Radar lê as empresas de
 * empresas-workable.txt pela API pública de vagas da própria página (sem chave; o robots.txt do site libera).
 * Só ficam as vagas do Brasil. O nome da empresa vem da linha do arquivo, da resposta da API ou do código.
 */
@Component
public class WorkableFonte implements FonteVagas {

    static final String API = "https://apply.workable.com/api/v1/widget/accounts/";
    static final String ARQUIVO = "empresas-workable.txt";
    /** apply.workable.com/empresa/... ou empresa.workable.com. */
    static final Pattern LINK = Pattern.compile(
            "(?:apply\\.workable\\.com/|//(?!apply\\.|www\\.))([a-z0-9_-]+)(?=/|\\.workable|$)");
    static final Map<String, String> PADRAO = Map.of();

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Path arquivo;
    private final GreenhouseFonte.Http http;

    @Autowired
    public WorkableFonte(@Value("${radar.home:.}") String home) {
        this(home, GreenhouseFonte.comHttpJson("Workable"));
    }

    WorkableFonte(String home, GreenhouseFonte.Http http) {
        this.arquivo = Path.of(home, ARQUIVO);
        this.http = http;
    }

    @Override
    public String nome() {
        return "workable";
    }

    @Override
    public List<Vaga> buscar() throws IOException, InterruptedException {
        return GreenhouseFonte.buscarTodas(ListaEmpresas.ler(arquivo, PADRAO, LINK), "Workable",
                (codigo, nome) -> converter(http.get(URI.create(API + codigo + "?details=true"), codigo),
                        nome.isEmpty() ? LeverFonte.nomePeloCodigo(codigo) : nome));
    }

    /** {@code empresa} é o nome de reserva; se a resposta traz o nome da conta e a linha do arquivo não, vale o da resposta. */
    static List<Vaga> converter(String json, String empresa) {
        JsonNode raiz = JSON.readTree(json);
        String nomeConta = GreenhouseFonte.texto(raiz, "name");
        String nome = nomeConta.isEmpty() ? empresa : nomeConta;
        List<Vaga> out = new ArrayList<>();
        for (JsonNode j : raiz.path("jobs")) {
            String titulo = GreenhouseFonte.texto(j, "title");
            String url = GreenhouseFonte.texto(j, "url");
            if (url.isEmpty()) {
                url = GreenhouseFonte.texto(j, "shortlink");
            }
            JsonNode loc = j.path("location");
            String lugar = GreenhouseFonte.texto(loc, "location_str");
            LocalEscrito local = LocalEscrito.de(lugar);
            boolean gringa = local.modelo().equals("exterior");
            if (titulo.isEmpty() || url.isEmpty() || !(gringa || doBrasil(GreenhouseFonte.texto(loc, "country_code"), lugar))) {
                continue;
            }
            boolean remota = loc.path("telecommuting").asBoolean(false);
            String modelo = gringa ? "exterior" : switch (GreenhouseFonte.texto(loc, "workplace_type")) {
                case "remote" -> "remoto";
                case "hybrid" -> "hibrido";
                case "on_site", "onsite" -> "presencial";
                default -> remota ? "remoto" : local.modelo();
            };
            String cidade = GreenhouseFonte.texto(loc, "city");
            if (cidade.isEmpty()) {
                cidade = local.cidade();
            }
            if (modelo.equals("remoto")) {
                cidade = "";
            }
            String uf = modelo.equals("remoto") ? "" : local.uf();
            if (uf.isEmpty() && !modelo.equals("remoto")) {
                uf = ufDoEstado(GreenhouseFonte.texto(loc, "region_code"), GreenhouseFonte.texto(loc, "region"));
            }
            out.add(Vaga.nova("workable", titulo, nome, cidade, uf, modelo, url, descricao(j), publicada(j)));
        }
        return out;
    }

    private static String descricao(JsonNode j) {
        String a = Textos.htmlParaTexto(GreenhouseFonte.texto(j, "description"));
        String b = Textos.htmlParaTexto(GreenhouseFonte.texto(j, "full_description"));
        return (a + (a.isEmpty() || b.isEmpty() ? "" : "\n\n") + b).strip();
    }

    private static Instant publicada(JsonNode j) {
        for (String campo : new String[] {"published_on", "created_at"}) {
            String t = GreenhouseFonte.texto(j, campo);
            if (t.length() >= 10) {
                try {
                    return LocalDate.parse(t.substring(0, 10)).atStartOfDay(ZoneId.of("America/Sao_Paulo")).toInstant();
                } catch (RuntimeException e) {
                    // data ilegível: tenta o próximo campo
                }
            }
        }
        return null;
    }

    private static final Map<String, String> ESTADOS = Map.ofEntries(
            Map.entry("acre", "AC"), Map.entry("alagoas", "AL"), Map.entry("amapa", "AP"), Map.entry("amazonas", "AM"),
            Map.entry("bahia", "BA"), Map.entry("ceara", "CE"), Map.entry("distrito federal", "DF"),
            Map.entry("espirito santo", "ES"), Map.entry("goias", "GO"), Map.entry("maranhao", "MA"),
            Map.entry("mato grosso", "MT"), Map.entry("mato grosso do sul", "MS"), Map.entry("minas gerais", "MG"),
            Map.entry("para", "PA"), Map.entry("paraiba", "PB"), Map.entry("parana", "PR"), Map.entry("pernambuco", "PE"),
            Map.entry("piaui", "PI"), Map.entry("rio de janeiro", "RJ"), Map.entry("rio grande do norte", "RN"),
            Map.entry("rio grande do sul", "RS"), Map.entry("rondonia", "RO"), Map.entry("roraima", "RR"),
            Map.entry("santa catarina", "SC"), Map.entry("sao paulo", "SP"), Map.entry("sergipe", "SE"),
            Map.entry("tocantins", "TO"));

    /** A sigla que a API mandar ("SC") ou, na falta dela, a sigla do estado escrito por extenso. */
    static String ufDoEstado(String sigla, String estado) {
        if (sigla.length() == 2) {
            return sigla.toUpperCase(java.util.Locale.ROOT);
        }
        String uf = ESTADOS.get(Textos.normalizar(estado));
        return uf == null ? (estado.length() == 2 ? estado.toUpperCase(java.util.Locale.ROOT) : "") : uf;
    }

    static boolean doBrasil(String codigoPais, String lugar) {
        if (!codigoPais.isEmpty()) {
            return codigoPais.equalsIgnoreCase("BR");
        }
        String n = Textos.normalizar(lugar);
        return n.contains("brasil") || n.contains("brazil");
    }
}
