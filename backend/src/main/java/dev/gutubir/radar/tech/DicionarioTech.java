package dev.gutubir.radar.tech;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Nomes canônicos de tecnologias e os jeitos como aparecem nas vagas. O perfil.yaml usa os nomes canônicos.
 * Metodologias e soft skills ficam de fora de propósito: só tecnologia decide a faixa.
 */
@Component
public class DicionarioTech {

    private static final String ANTES = "(?<![\\p{L}\\p{N}#+.])";
    private static final String DEPOIS = "(?![\\p{L}\\p{N}#+])";

    private final Map<String, Pattern> padroes = new LinkedHashMap<>();

    public DicionarioTech() {
        // canônico -> alternativas (regex, sem as bordas)
        add("Java", "java(?!\\s*script)");
        add("Spring Boot", "spring\\s*boot", "spring\\s*framework", "spring(?!\\s*(boot|framework))");
        add("Kotlin", "kotlin");
        add("JavaScript", "javascript", "js", "ecmascript", "es6");
        add("TypeScript", "typescript");
        add("Node.js", "node\\.?js", "node");
        add("Express", "express\\.?js", "express(?=\\s*(e|,|/|\\)|$))");
        add("NestJS", "nest\\.?js");
        add("React", "react(?!\\s*native)", "react\\.?js");
        add("React Native", "react\\s*native");
        add("Next.js", "next\\.?js");
        add("Angular", "angular");
        add("Vue.js", "vue\\.?js", "vue");
        add("HTML", "html5?");
        add("CSS", "css3?");
        add("Sass", "sass", "scss");
        add("Tailwind CSS", "tailwind(\\s*css)?");
        add("Bootstrap", "bootstrap");
        add("Vite", "vite");
        add("Python", "python");
        add("Django", "django");
        add("Flask", "flask");
        add("FastAPI", "fast\\s*api");
        add("C#", "c#", "csharp", "c\\s*sharp");
        add(".NET", "\\.net(\\s*core)?", "dotnet", "asp\\.net");
        add("PHP", "php");
        add("Laravel", "laravel");
        add("Go", "golang");
        add("Rust", "rust");
        add("Ruby", "ruby");
        add("Ruby on Rails", "rails", "ruby\\s*on\\s*rails");
        add("Delphi", "delphi");
        add("C++", "c\\+\\+");
        add("Flutter", "flutter");
        add("Dart", "dart");
        add("Swift", "swift");
        add("SQL", "sql(?!\\s*server)");
        add("PostgreSQL", "postgre\\s*sql", "postgres");
        add("MySQL", "mysql");
        add("SQL Server", "sql\\s*server", "mssql");
        add("Oracle", "oracle", "pl/sql");
        add("MongoDB", "mongo\\s*db", "mongo");
        add("Redis", "redis");
        add("Docker", "docker");
        add("Kubernetes", "kubernetes", "k8s");
        add("AWS", "aws", "amazon\\s*web\\s*services");
        add("Azure", "azure");
        add("GCP", "gcp", "google\\s*cloud");
        add("Git", "git(?!\\s*(hub|lab))");
        add("GitHub", "github");
        add("GitLab", "gitlab");
        add("CI/CD", "ci\\s*/\\s*cd", "pipelines?\\s*de\\s*ci");
        add("Linux", "linux");
        add("REST", "rest(ful)?(?=\\s*(api|apis|,|/|e\\s|$))", "apis?\\s*rest(ful)?");
        add("GraphQL", "graphql");
        add("Microsserviços", "micro\\s*servi[cç]os?", "microservices?");
        add("Kafka", "kafka");
        add("RabbitMQ", "rabbit\\s*mq");
        add("JUnit", "junit");
        add("Jest", "jest");
        add("Cypress", "cypress");
        add("Selenium", "selenium");
        add("Power BI", "power\\s*bi");
        add("Redes TCP/IP", "tcp\\s*/\\s*ip");
        add("COBOL", "cobol");
        add("UiPath", "ui\\s*path");
        // "Go" sozinho só em maiúscula, para não pegar o verbo em inglês
        padroes.put("Go", Pattern.compile(
                "(?i:" + ANTES + "golang" + DEPOIS + ")|(?<![\\p{L}\\p{N}])Go(?![\\p{L}\\p{N}!])"));
    }

    private void add(String canonica, String... alternativas) {
        String alt = String.join("|", alternativas);
        padroes.put(canonica, Pattern.compile(ANTES + "(?:" + alt + ")" + DEPOIS,
                Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
    }

    /** Tecnologias citadas no texto, na ordem do dicionário. */
    public Set<String> canonicas(String texto) {
        Set<String> achadas = new LinkedHashSet<>();
        if (texto == null) {
            return achadas;
        }
        padroes.forEach((nome, p) -> {
            if (p.matcher(texto).find()) {
                achadas.add(nome);
            }
        });
        return achadas;
    }

    public Set<String> todas() {
        return padroes.keySet();
    }
}
