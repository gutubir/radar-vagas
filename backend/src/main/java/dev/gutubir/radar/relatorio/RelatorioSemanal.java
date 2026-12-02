package dev.gutubir.radar.relatorio;

import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.vaga.Faixa;
import dev.gutubir.radar.vaga.Trilha;
import dev.gutubir.radar.vaga.Vaga;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/** Relatório de mercado: o que mais aparece nas vagas da semana e o que falta no perfil. */
public final class RelatorioSemanal {

    static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    static final int SEMANAS_EVOLUCAO = 8;

    private static final Map<String, String> IDEIAS = Map.ofEntries(
            Map.entry("C#", "Refazer a API do Controle de Estoque em C# com ASP.NET Core e Entity Framework."),
            Map.entry(".NET", "Uma Web API em ASP.NET Core com autenticação JWT e testes com xUnit."),
            Map.entry("Go", "Um encurtador de links em Go com API REST e PostgreSQL."),
            Map.entry("Rust", "Uma ferramenta de linha de comando em Rust (ex.: renomeador de arquivos em lote)."),
            Map.entry("Kotlin", "Converter um serviço do Controle de Estoque para Kotlin com Spring Boot."),
            Map.entry("AWS", "Publicar a API do Controle de Estoque na AWS (EC2 ou Elastic Beanstalk + RDS)."),
            Map.entry("Azure", "Publicar uma API no Azure App Service com banco Azure SQL."),
            Map.entry("Docker", "Colocar o Controle de Estoque inteiro em docker-compose (API + banco + front)."),
            Map.entry("Kubernetes", "Subir a API num cluster local (kind/minikube) com Deployment e Service."),
            Map.entry("TypeScript", "Migrar o front do Controle de Estoque para TypeScript."),
            Map.entry("Angular", "Refazer o front do Controle de Estoque em Angular."),
            Map.entry("Vue.js", "Refazer o front do Controle de Estoque em Vue.js."),
            Map.entry("Next.js", "Um portfólio pessoal em Next.js puxando seus repositórios do GitHub."),
            Map.entry("Node.js", "Uma API REST em Node.js + Express com testes em Jest."),
            Map.entry("PHP", "Um CRUD em PHP com Laravel e MySQL."),
            Map.entry("Laravel", "Um CRUD em Laravel com autenticação."),
            Map.entry("MongoDB", "Trocar o banco de um projeto pequeno por MongoDB e comparar."),
            Map.entry("Redis", "Adicionar cache com Redis nos relatórios do Controle de Estoque."),
            Map.entry("Kafka", "Publicar eventos de entrada/saída do estoque em Kafka e consumir em outro serviço."),
            Map.entry("RabbitMQ", "Fila de processamento de pedidos com RabbitMQ entre dois serviços."),
            Map.entry("CI/CD", "Pipeline no GitHub Actions rodando testes e build a cada push."),
            Map.entry("JUnit", "Cobrir a API do Controle de Estoque com testes JUnit."),
            Map.entry("Jest", "Testes com Jest no front do Controle de Estoque."),
            Map.entry("Flutter", "Um app Flutter que consome a API do Controle de Estoque."),
            Map.entry("React Native", "Um app React Native que consome a API do Controle de Estoque."),
            Map.entry("GraphQL", "Expor os dados do Controle de Estoque também via GraphQL."),
            Map.entry("Linux", "Hospedar um projeto num servidor Linux (VPS) com Nginx."),
            Map.entry("Power BI", "Um painel no Power BI com os relatórios do Controle de Estoque."));

    private RelatorioSemanal() {}

    public static Relatorio gerar(LocalDate segunda, List<Vaga> todas, Perfil perfil) {
        return gerar(segunda, todas, perfil, Trilha.DEV);
    }

    /** Cada trilha tem o seu relatório: o ranking de tecnologias de DevOps não se mistura com o de desenvolvimento. */
    public static Relatorio gerar(LocalDate segunda, List<Vaga> todasAsVagas, Perfil perfil, Trilha trilha) {
        List<Vaga> todas = todasAsVagas.stream().filter(v -> Trilha.de(v) == trilha).toList();
        List<Vaga> daSemana = daSemana(todas, segunda);

        Map<String, Integer> contagem = new HashMap<>();
        Map<String, Integer> liberaria = new HashMap<>();
        for (Vaga v : daSemana) {
            Set<String> techs = new LinkedHashSet<>(v.obrigatorias());
            techs.addAll(v.desejaveis());
            techs.forEach(t -> contagem.merge(t, 1, Integer::sum));
            if (v.faixa() != Faixa.COMBINA) {
                v.faltando().forEach(t -> liberaria.merge(t, 1, Integer::sum));
            }
        }
        List<ContagemTech> ranking = contagem.entrySet().stream()
                .map(e -> new ContagemTech(e.getKey(), e.getValue(),
                        perfil.nivelDe(e.getKey()).map(n -> n.yaml()).orElse(null),
                        liberaria.getOrDefault(e.getKey(), 0)))
                .sorted(Comparator.comparingInt(ContagemTech::vagas).reversed()
                        .thenComparing(Comparator.comparingInt(ContagemTech::liberaria).reversed())
                        .thenComparing(ContagemTech::tecnologia))
                .toList();
        List<ContagemTech> top = ranking.stream().filter(c -> c.nivel() == null).limit(3).toList();
        Map<String, String> ideias = new LinkedHashMap<>();
        top.forEach(c -> ideias.put(c.tecnologia(), IDEIAS.getOrDefault(c.tecnologia(),
                "Um projeto pequeno usando " + c.tecnologia() + " junto com o que você já sabe (ex.: uma API REST)"
                        + ", publicado no GitHub com README.")));

        List<Relatorio.SemanaResumo> evolucao = new ArrayList<>();
        for (int i = SEMANAS_EVOLUCAO - 1; i >= 0; i--) {
            LocalDate s = segunda.minusWeeks(i);
            List<Vaga> vs = daSemana(todas, s);
            evolucao.add(new Relatorio.SemanaResumo(s, vs.size(), conta(vs, Faixa.COMBINA), conta(vs, Faixa.PARCIAL),
                    conta(vs, Faixa.FORA)));
        }
        Map<String, Long> porFaixa = daSemana.stream().filter(v -> v.faixa() != null)
                .collect(Collectors.groupingBy(v -> v.faixa().name(), TreeMap::new, Collectors.counting()));
        return new Relatorio(segunda, daSemana.size(), porFaixa, ranking, top, ideias, evolucao);
    }

    public static LocalDate segundaDe(LocalDate dia) {
        return dia.minusDays(dia.getDayOfWeek().getValue() - 1L);
    }

    private static List<Vaga> daSemana(List<Vaga> todas, LocalDate segunda) {
        Instant ini = segunda.atStartOfDay(FUSO).toInstant();
        Instant fim = segunda.plusWeeks(1).atStartOfDay(FUSO).toInstant();
        return todas.stream().filter(v -> !v.coletadaEm().isBefore(ini) && v.coletadaEm().isBefore(fim)).toList();
    }

    private static long conta(List<Vaga> vs, Faixa f) {
        return vs.stream().filter(v -> v.faixa() == f).count();
    }
}
