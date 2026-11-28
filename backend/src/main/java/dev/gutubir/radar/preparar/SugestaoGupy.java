package dev.gutubir.radar.preparar;

import dev.gutubir.radar.coleta.Textos;
import dev.gutubir.radar.tech.DicionarioTech;
import dev.gutubir.radar.vaga.Vaga;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Na personalização da candidatura, a Gupy deixa escolher 3 habilidades do perfil de lá. Isto escolhe as 3 que
 * mais combinam com a vaga, da lista "gupy" do perfil.yaml.
 *
 * <p>Pontos: tecnologia que a vaga exige 10, habilidade ligada a uma exigida (ex.: "Banco de Dados" quando pede
 * PostgreSQL) 7, diferencial 6, citada no texto 4, comportamental citada no texto 2.
 */
@Component
public class SugestaoGupy {

    public record Escolha(String habilidade, String motivo) {}

    /** Habilidade da Gupy que não é uma tecnologia do dicionário, mas se liga a algumas. */
    private static final Map<String, Set<String>> RELACIONADAS = Map.of(
            "versionamento de codigo", Set.of("Git", "GitHub", "GitLab"),
            "banco de dados", Set.of("SQL", "PostgreSQL", "MySQL", "SQL Server", "Oracle", "MongoDB", "Redis"),
            "api", Set.of("REST", "GraphQL"),
            "testes de software", Set.of("JUnit", "Jest", "Cypress", "Selenium"));

    /** Palavras do texto da vaga que indicam a habilidade. */
    private static final Map<String, Pattern> PALAVRAS = Map.ofEntries(
            Map.entry("versionamento de codigo", p("versionamento|controle de versao")),
            Map.entry("banco de dados", p("bancos? de dados")),
            Map.entry("api", p("apis?")),
            Map.entry("programacao orientada a objetos", p("orienta\\w+ a objetos|poo")),
            Map.entry("logica de programacao", p("logica de programacao")),
            Map.entry("testes de software", p("testes?|qa|qualidade de software")),
            Map.entry("suporte tecnico", p("suporte")),
            Map.entry("inteligencia artificial", p("inteligencia artificial|ia|llms?|machine learning")),
            Map.entry("trabalho em equipe", p("equipe|trabalho em time|colaborativ\\w*")),
            Map.entry("resolucao de problemas", p("resol\\w+ (de )?problemas|resolver problemas")),
            Map.entry("comunicacao", p("comunica\\w*")),
            Map.entry("proatividade", p("proativ\\w*")),
            Map.entry("organizacao", p("organizad\\w*|organizacao")));

    private static final Set<String> COMPORTAMENTAIS = Set.of("trabalho em equipe", "resolucao de problemas",
            "comunicacao", "proatividade", "organizacao");

    private final DicionarioTech dicionario;

    public SugestaoGupy(DicionarioTech dicionario) {
        this.dicionario = dicionario;
    }

    private static Pattern p(String alternativas) {
        return Pattern.compile("\\b(" + alternativas + ")\\b");
    }

    private record Pontuada(Escolha escolha, int pontos, int ordem) {}

    public List<Escolha> escolher(List<String> gupy, Vaga v) {
        String texto = v.titulo() + "\n" + v.descricao();
        String normal = Textos.normalizar(texto);
        Set<String> citadas = dicionario.canonicas(texto);
        List<Pontuada> pontuadas = new ArrayList<>();
        for (int i = 0; i < gupy.size(); i++) {
            String hab = gupy.get(i);
            String chave = Textos.normalizar(hab).strip();
            Set<String> techs = dicionario.canonicas(hab);
            Pontuada p = null;
            for (String t : techs) {
                if (v.obrigatorias().contains(t)) {
                    p = melhor(p, new Pontuada(new Escolha(hab, "A vaga pede " + t + "."), 10, i));
                } else if (v.desejaveis().contains(t)) {
                    p = melhor(p, new Pontuada(new Escolha(hab, t + " é diferencial na vaga."), 6, i));
                } else if (citadas.contains(t)) {
                    p = melhor(p, new Pontuada(new Escolha(hab, "A vaga cita " + t + "."), 4, i));
                }
            }
            for (String t : RELACIONADAS.getOrDefault(chave, Set.of())) {
                if (v.obrigatorias().contains(t)) {
                    p = melhor(p, new Pontuada(new Escolha(hab, "A vaga pede " + t + "."), 7, i));
                }
            }
            Pattern palavras = PALAVRAS.get(chave);
            if (p == null && palavras != null && palavras.matcher(normal).find()) {
                boolean comportamental = COMPORTAMENTAIS.contains(chave);
                p = new Pontuada(new Escolha(hab, "A descrição fala disso."), comportamental ? 2 : 4, i);
            }
            if (p != null) {
                pontuadas.add(p);
            }
        }
        return pontuadas.stream()
                .sorted(Comparator.comparingInt(Pontuada::pontos).reversed().thenComparingInt(Pontuada::ordem))
                .limit(3).map(Pontuada::escolha).toList();
    }

    private static Pontuada melhor(Pontuada atual, Pontuada nova) {
        return atual == null || nova.pontos() > atual.pontos() ? nova : atual;
    }
}
