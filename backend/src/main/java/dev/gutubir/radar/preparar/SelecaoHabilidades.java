package dev.gutubir.radar.preparar;

import dev.gutubir.radar.coleta.Textos;
import dev.gutubir.radar.perfil.Nivel;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.vaga.Vaga;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Escolhe as habilidades técnicas do currículo de uma vaga, em vez de listar o perfil inteiro:
 * <ol>
 * <li>tudo que a vaga pede e está no perfil (o que está "em estudo" só entra assim);</li>
 * <li>o núcleo ({@code principais:} do perfil.yaml), em toda vaga;</li>
 * <li>o resto do perfil que é da mesma área da vaga (back-end, front-end...), até {@link #MAXIMO} itens.</li>
 * </ol>
 * Bancos relacionais viram um item só ("SQL (PostgreSQL)"), assim como Git/GitHub e HTML/CSS, e o resultado vem
 * agrupado por tipo (Linguagens, Back-end, Banco de dados...).
 */
final class SelecaoHabilidades {

    /** Itens no currículo (depois de juntar SQL, Git e HTML). O que a vaga pede entra mesmo passando disso. */
    static final int MAXIMO = 12;

    enum Tipo {
        LINGUAGEM("Linguagens"), BACKEND("Back-end"), FRONTEND("Front-end"), MOBILE("Mobile"),
        BANCO("Banco de dados"), FERRAMENTA("Ferramentas"), SUPORTE("Infraestrutura e suporte"),
        METODO("Metodologias");

        final String titulo;

        Tipo(String titulo) {
            this.titulo = titulo;
        }
    }

    private static final Map<String, Tipo> TIPOS = new LinkedHashMap<>();

    private static void tipo(Tipo t, String... nomes) {
        for (String n : nomes) {
            TIPOS.put(n.toLowerCase(Locale.ROOT), t);
        }
    }

    static {
        tipo(Tipo.LINGUAGEM, "Java", "Kotlin", "JavaScript", "TypeScript", "Python", "C#", "PHP", "Go", "Rust", "Ruby",
                "Delphi", "C++", "Dart", "Swift", "COBOL");
        tipo(Tipo.BACKEND, "Spring Boot", "Node.js", "Express", "NestJS", "Django", "Flask", "FastAPI", ".NET",
                "Laravel", "Ruby on Rails", "REST", "GraphQL", "Microsserviços", "Kafka", "RabbitMQ");
        tipo(Tipo.FRONTEND, "React", "Next.js", "Angular", "Vue.js", "HTML", "CSS", "Sass", "Tailwind CSS",
                "Bootstrap", "Vite");
        tipo(Tipo.MOBILE, "React Native", "Flutter", "iOS");
        tipo(Tipo.BANCO, "SQL", "PostgreSQL", "MySQL", "SQL Server", "Oracle", "MongoDB", "Redis", "Power BI");
        tipo(Tipo.FERRAMENTA, "Docker", "Kubernetes", "AWS", "Azure", "GCP", "Git", "GitHub", "GitLab", "CI/CD",
                "JUnit", "Jest", "Cypress", "Selenium", "UiPath");
        tipo(Tipo.SUPORTE, "Linux", "Redes TCP/IP", "GLPI");
        tipo(Tipo.METODO, "Scrum");
    }

    /** Bancos que viram "SQL (...)". */
    private static final List<String> RELACIONAIS = List.of("PostgreSQL", "MySQL", "SQL Server", "Oracle");
    /** Linguagens que fazem sentido numa vaga só de front-end ou mobile. */
    private static final Set<String> LINGUAGENS_FRONT = Set.of("javascript", "typescript", "dart", "swift", "kotlin");

    private static final Pattern FRONT = Pattern.compile("\\b(front\\s*-?\\s*end|frontend|ui|interface)\\b");
    private static final Pattern BACK = Pattern.compile("\\b(back\\s*-?\\s*end|backend|api|apis)\\b");
    private static final Pattern FULL = Pattern.compile("\\b(full\\s*-?\\s*stack|fullstack)\\b");
    private static final Pattern MOBILE_TITULO = Pattern.compile("\\b(mobile|android|ios|flutter|react native)\\b");
    private static final Pattern SUPORTE_TITULO = Pattern.compile(
            "\\b(suporte|infra\\w*|redes|help ?desk|service ?desk|sustentacao|n1|n2|tecnico de ti)\\b");
    private static final Pattern DADOS_TITULO = Pattern.compile("\\b(dados|data|bi|analytics)\\b");

    private SelecaoHabilidades() {}

    static List<CurriculoAdaptado.Habilidade> escolher(Perfil perfil, Vaga vaga) {
        Set<String> pedidas = new LinkedHashSet<>();
        vaga.obrigatorias().forEach(t -> pedidas.add(t.toLowerCase(Locale.ROOT)));
        vaga.desejaveis().forEach(t -> pedidas.add(t.toLowerCase(Locale.ROOT)));
        Set<Tipo> area = area(vaga, pedidas);
        Map<String, Nivel> hab = perfil.habilidades();

        // ordem de prioridade: pedidas, núcleo, mesma área (usa antes de básico)
        List<String> escolhidas = new ArrayList<>();
        hab.keySet().stream().filter(n -> pedidas.contains(n.toLowerCase(Locale.ROOT))).sorted()
                .forEach(escolhidas::add);
        for (String n : perfil.principais()) {
            String nome = nomeNoPerfil(hab, n);
            if (nome != null && hab.get(nome) != Nivel.ESTUDO && tipoPermitido(nome, area)
                    && !escolhidas.contains(nome)) {
                escolhidas.add(nome);
            }
        }
        hab.entrySet().stream()
                .filter(e -> e.getValue() != Nivel.ESTUDO && !escolhidas.contains(e.getKey())
                        && tipoPermitido(e.getKey(), area) && daArea(e.getKey(), area))
                .sorted(Map.Entry.<String, Nivel>comparingByValue().thenComparing(Map.Entry.comparingByKey()))
                .forEach(e -> escolhidas.add(e.getKey()));

        int obrigatorias = (int) escolhidas.stream().filter(n -> pedidas.contains(n.toLowerCase(Locale.ROOT))).count();
        List<CurriculoAdaptado.Habilidade> itens = juntar(escolhidas, hab, pedidas);
        // corta o excedente pelo fim (área, depois núcleo), sem tirar o que a vaga pede
        List<CurriculoAdaptado.Habilidade> cortados = new ArrayList<>();
        for (CurriculoAdaptado.Habilidade h : itens) {
            boolean pedida = h.pedida();
            if (pedida || cortados.size() < Math.max(MAXIMO, obrigatorias)) {
                cortados.add(h);
            }
        }
        // agrupa por tipo; dentro do tipo, o que a vaga pede primeiro, depois usa, básico, em estudo
        return cortados.stream().sorted(Comparator.comparing((CurriculoAdaptado.Habilidade h) -> Tipo.valueOf(h.grupo()))
                .thenComparing(h -> !h.pedida()).thenComparing(CurriculoAdaptado.Habilidade::nivel)
                .thenComparing(h -> cortados.indexOf(h))).toList();
    }

    /** Back-end, front-end... pelo título da vaga e pelas tecnologias que ela pede. */
    static Set<Tipo> area(Vaga vaga, Set<String> pedidas) {
        String titulo = Textos.normalizar(vaga.titulo()).replaceAll("[()\\[\\]/|,.]", " ");
        Set<Tipo> area = EnumSet.noneOf(Tipo.class);
        if (FULL.matcher(titulo).find()) {
            area.add(Tipo.BACKEND);
            area.add(Tipo.FRONTEND);
        }
        if (FRONT.matcher(titulo).find()) {
            area.add(Tipo.FRONTEND);
        }
        if (BACK.matcher(titulo).find()) {
            area.add(Tipo.BACKEND);
        }
        if (MOBILE_TITULO.matcher(titulo).find()) {
            area.add(Tipo.MOBILE);
        }
        if (SUPORTE_TITULO.matcher(titulo).find()) {
            area.add(Tipo.SUPORTE);
        }
        if (DADOS_TITULO.matcher(titulo).find()) {
            area.add(Tipo.BANCO);
        }
        if (area.isEmpty()) {
            for (String p : pedidas) {
                Tipo t = TIPOS.get(p);
                if (t == Tipo.BACKEND || t == Tipo.FRONTEND || t == Tipo.MOBILE) {
                    area.add(t);
                }
            }
        }
        if (area.isEmpty()) { // "Desenvolvedor Júnior" sem pista: back e front
            area.add(Tipo.BACKEND);
            area.add(Tipo.FRONTEND);
        }
        return area;
    }

    /** Suporte e metodologia só entram em vaga de suporte (ou quando a vaga pede, pelo passo 1). */
    private static boolean tipoPermitido(String nome, Set<Tipo> area) {
        Tipo t = tipo(nome);
        return switch (t) {
            case SUPORTE -> area.contains(Tipo.SUPORTE);
            case METODO -> false;
            default -> true;
        };
    }

    private static boolean daArea(String nome, Set<Tipo> area) {
        Tipo t = tipo(nome);
        boolean back = area.contains(Tipo.BACKEND);
        boolean front = area.contains(Tipo.FRONTEND) || area.contains(Tipo.MOBILE);
        return switch (t) {
            case LINGUAGEM -> back || area.contains(Tipo.BANCO)
                    || front && LINGUAGENS_FRONT.contains(nome.toLowerCase(Locale.ROOT));
            case BACKEND -> back;
            case FRONTEND -> front;
            case MOBILE -> area.contains(Tipo.MOBILE);
            case BANCO -> back || area.contains(Tipo.BANCO) || area.contains(Tipo.SUPORTE);
            case FERRAMENTA -> true;
            case SUPORTE -> area.contains(Tipo.SUPORTE);
            case METODO -> false;
        };
    }

    static Tipo tipo(String nome) {
        return TIPOS.getOrDefault(nome.toLowerCase(Locale.ROOT), Tipo.FERRAMENTA);
    }

    /** SQL + bancos relacionais, Git + GitHub e HTML + CSS viram um item cada. */
    static List<CurriculoAdaptado.Habilidade> juntar(List<String> escolhidas, Map<String, Nivel> hab,
            Set<String> pedidas) {
        List<CurriculoAdaptado.Habilidade> out = new ArrayList<>();
        Set<String> usadas = new LinkedHashSet<>();
        for (String nome : escolhidas) {
            if (usadas.contains(nome)) {
                continue;
            }
            usadas.add(nome);
            String chave = nome.toLowerCase(Locale.ROOT);
            boolean pedida = pedidas.contains(chave);
            Nivel nivel = hab.get(nome);
            String exibido = nome;
            if (chave.equals("sql") || RELACIONAIS.stream().anyMatch(r -> r.equalsIgnoreCase(nome))) {
                String sql = nomeNoPerfil(hab, "SQL");
                List<String> bancos = RELACIONAIS.stream().map(r -> nomeNoPerfil(hab, r)).filter(r -> r != null)
                        .toList();
                List<String> pedidosBancos = bancos.stream().filter(b -> pedidas.contains(b.toLowerCase(Locale.ROOT)))
                        .toList();
                List<String> mostrar = pedidosBancos.isEmpty()
                        ? bancos.stream().filter(b -> hab.get(b) != Nivel.ESTUDO).toList() : pedidosBancos;
                if (sql != null) {
                    exibido = mostrar.isEmpty() ? sql : sql + " (" + String.join(", ", mostrar) + ")";
                    nivel = melhor(hab.get(sql), mostrar.stream().map(hab::get).toList());
                    pedida = pedida || pedidas.contains("sql") || !pedidosBancos.isEmpty();
                    usadas.add(sql);
                    usadas.addAll(bancos);
                }
                out.add(new CurriculoAdaptado.Habilidade(exibido, nivel, Tipo.BANCO.name(), pedida));
                continue;
            }
            String par = chave.equals("git") ? "GitHub" : chave.equals("github") ? "Git"
                    : chave.equals("html") ? "CSS" : chave.equals("css") ? "HTML" : null;
            String outro = par == null ? null : nomeNoPerfil(hab, par);
            if (outro != null) {
                boolean primeiro = chave.equals("git") || chave.equals("html");
                exibido = primeiro ? nome + "/" + outro : outro + "/" + nome;
                nivel = melhor(nivel, List.of(hab.get(outro)));
                pedida = pedida || pedidas.contains(outro.toLowerCase(Locale.ROOT));
                usadas.add(outro);
            }
            out.add(new CurriculoAdaptado.Habilidade(exibido, nivel, tipo(nome).name(), pedida));
        }
        return out;
    }

    private static Nivel melhor(Nivel a, List<Nivel> outros) {
        Nivel m = a;
        for (Nivel n : outros) {
            if (n != null && (m == null || n.compareTo(m) < 0)) {
                m = n;
            }
        }
        return m;
    }

    private static String nomeNoPerfil(Map<String, Nivel> hab, String nome) {
        return hab.keySet().stream().filter(k -> k.equalsIgnoreCase(nome)).findFirst().orElse(null);
    }
}
