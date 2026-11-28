package dev.gutubir.radar.preparar;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.tech.DicionarioTech;
import dev.gutubir.radar.vaga.Vaga;
import java.util.List;
import org.junit.jupiter.api.Test;

class SugestaoGupyTest {

    static final List<String> GUPY = List.of("Java", "Spring Boot", "JavaScript", "React (software)", "SQL",
            "PostgreSQL", "Banco de Dados", "API REST", "HTML5", "CSS3", "Git", "Versionamento de Código", "Docker",
            "Linux", "Scrum", "Programação Orientada a Objetos", "Testes de Software", "Suporte Técnico",
            "Trabalho em Equipe", "Comunicação", "Proatividade");

    SugestaoGupy sugestao = new SugestaoGupy(new DicionarioTech());

    static Vaga vaga(String titulo, List<String> obrigatorias, List<String> desejaveis, String descricao) {
        return Vaga.nova("gupy", titulo, "E", "", "", "remoto", "https://x/" + titulo.hashCode(), descricao, null)
                .comClassificacao(obrigatorias, desejaveis, null, List.of());
    }

    @Test
    void escolheOQueAVagaPedePrimeiro() {
        Vaga v = vaga("Desenvolvedor Java Júnior", List.of("Java", "Spring Boot", "PostgreSQL", "Kafka"),
                List.of("Docker"), "Requisitos: Java, Spring Boot, PostgreSQL. Diferencial: Docker.");
        List<SugestaoGupy.Escolha> e = sugestao.escolher(GUPY, v);

        assertThat(e).hasSize(3);
        assertThat(e).extracting(SugestaoGupy.Escolha::habilidade)
                .containsExactly("Java", "Spring Boot", "PostgreSQL");
        assertThat(e.get(0).motivo()).contains("pede");
    }

    @Test
    void habilidadeDaGupyComNomeDiferenteContaPelaTecnologia() {
        Vaga v = vaga("Dev Front-end Jr", List.of("React", "CSS", "Git"), List.of(), "React, CSS e Git.");
        assertThat(sugestao.escolher(GUPY, v)).extracting(SugestaoGupy.Escolha::habilidade)
                .containsExactly("React (software)", "CSS3", "Git");
    }

    @Test
    void semTecnologiaUsaAsPalavrasDaDescricao() {
        Vaga v = vaga("Trainee de Qualidade (QA / Testes)", List.of(), List.of(),
                "Você vai executar testes e trabalhar em equipe, com boa comunicação, usando Scrum.");
        assertThat(sugestao.escolher(GUPY, v)).extracting(SugestaoGupy.Escolha::habilidade)
                .containsExactly("Scrum", "Testes de Software", "Trabalho em Equipe");
    }

    @Test
    void completaComSoftSkillQuandoFaltaTecnica() {
        Vaga v = vaga("Dev Júnior", List.of("Java"), List.of(), "Java. Buscamos alguém proativo.");
        assertThat(sugestao.escolher(GUPY, v)).extracting(SugestaoGupy.Escolha::habilidade)
                .startsWith("Java").contains("Proatividade").hasSize(2);
    }

    @Test
    void semListaDaGupyNaoSugereNada() {
        Vaga v = vaga("Dev Júnior", List.of("Java"), List.of(), "Java.");
        assertThat(sugestao.escolher(List.of(), v)).isEmpty();
    }
}
