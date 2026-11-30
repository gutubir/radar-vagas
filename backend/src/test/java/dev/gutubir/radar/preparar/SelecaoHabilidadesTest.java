package dev.gutubir.radar.preparar;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.perfil.Nivel;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.vaga.Vaga;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Com um perfil parecido com o real: 24 habilidades, algumas em estudo. */
class SelecaoHabilidadesTest {

    static Perfil perfil() {
        Map<String, Nivel> h = new LinkedHashMap<>();
        for (String s : List.of("Java", "Spring Boot", "JavaScript", "Python", "SQL", "PostgreSQL", "React", "HTML",
                "CSS", "Vite", "REST", "Git", "GitHub", "Redes TCP/IP", "Linux", "GLPI")) {
            h.put(s, Nivel.USA);
        }
        for (String s : List.of("TypeScript", "FastAPI", "MySQL", "Express", "Node.js", "Tailwind CSS", "Docker",
                "Scrum")) {
            h.put(s, Nivel.BASICO);
        }
        for (String s : List.of("C#", ".NET", "Kotlin", "Go", "PHP", "Laravel", "NestJS")) {
            h.put(s, Nivel.ESTUDO);
        }
        return new Perfil(null, null, null, null, null, h, null, null, null, null,
                List.of("Java", "Spring Boot", "SQL", "REST", "Git"));
    }

    static Vaga vaga(String titulo, List<String> obrig, List<String> desej) {
        return Vaga.nova("gupy", titulo, "ACME", "", "", "remoto", "https://x/" + titulo.hashCode(), "", null)
                .comClassificacao(obrig, desej, null, List.of());
    }

    static List<String> nomes(Perfil p, Vaga v) {
        return SelecaoHabilidades.escolher(p, v).stream().map(CurriculoAdaptado.Habilidade::nome).toList();
    }

    /** O montador tira antes o que está em estudo e a vaga não pede. */
    static Perfil paraVaga(Perfil p, Vaga v) {
        return MontadorCurriculo.paraVaga(p, new java.util.HashSet<>(v.obrigatorias().stream()
                .map(String::toLowerCase).toList()), new java.util.HashSet<>(v.desejaveis().stream()
                .map(String::toLowerCase).toList()));
    }

    @Test
    void vagaCsharpMostraOQuePedeONucleoEOBackEndSemSuporteNemFront() {
        Vaga v = vaga("Desenvolvedor(a) C#/.NET Júnior", List.of("C#", ".NET"), List.of());
        var itens = SelecaoHabilidades.escolher(paraVaga(perfil(), v), v);
        List<String> n = itens.stream().map(CurriculoAdaptado.Habilidade::nome).toList();

        assertThat(n).contains("C#", ".NET", "Java", "Spring Boot", "REST", "SQL (PostgreSQL, MySQL)", "Git/GitHub")
                .doesNotContain("GLPI", "Redes TCP/IP", "Linux", "Scrum", "CSS", "HTML/CSS", "Tailwind CSS", "Go",
                        "Kotlin", "PostgreSQL", "MySQL", "GitHub", "Git");
        assertThat(itens).hasSizeLessThanOrEqualTo(SelecaoHabilidades.MAXIMO);
        // agrupado: linguagens primeiro, com o que a vaga pede na frente
        assertThat(itens.get(0).nome()).isEqualTo("C#");
        assertThat(itens.get(0).tituloGrupo()).isEqualTo("Linguagens");
        assertThat(itens).extracting(CurriculoAdaptado.Habilidade::tituloGrupo).containsSubsequence(
                "Linguagens", "Back-end", "Banco de dados", "Ferramentas");
    }

    @Test
    void bancoQueAVagaPedeApareceSozinhoDentroDoSql() {
        Vaga v = vaga("Desenvolvedor Back-end Júnior", List.of("Java", "MySQL"), List.of());
        assertThat(nomes(perfil(), v)).contains("SQL (MySQL)").doesNotContain("SQL (PostgreSQL, MySQL)");
    }

    @Test
    void vagaFrontEndNaoLevaBackEnd() {
        Vaga v = vaga("Desenvolvedor Front-end Júnior", List.of("React", "TypeScript"), List.of("Tailwind CSS"));
        List<String> n = nomes(paraVaga(perfil(), v), v);
        assertThat(n).contains("React", "TypeScript", "Tailwind CSS", "JavaScript", "HTML/CSS", "Vite")
                .doesNotContain("FastAPI", "Express", "Python", "GLPI");
    }

    @Test
    void vagaDeSuporteLevaRedesLinuxEGlpi() {
        Vaga v = vaga("Analista de Suporte Júnior", List.of(), List.of());
        assertThat(nomes(perfil(), v)).contains("Redes TCP/IP", "Linux", "GLPI");
    }

    @Test
    void scrumSoQuandoAVagaPede() {
        assertThat(nomes(perfil(), vaga("Desenvolvedor Java Júnior", List.of("Java"), List.of()))).doesNotContain("Scrum");
        assertThat(nomes(perfil(), vaga("Desenvolvedor Java Júnior", List.of("Java"), List.of("Scrum"))))
                .contains("Scrum");
    }
}
