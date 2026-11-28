package dev.gutubir.radar.tech;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ExtratorTechTest {

    DicionarioTech dic = new DicionarioTech();
    ExtratorTech extrator = new ExtratorTech(dic);

    @Test
    void reconheceAliasesPeloNomeCanonico() {
        assertThat(dic.canonicas("Experiência com SpringBoot, JS, NodeJS, Postgres e CSharp/dotnet"))
                .contains("Spring Boot", "JavaScript", "Node.js", "PostgreSQL", "C#", ".NET");
        assertThat(dic.canonicas("Golang e Go são legais; vamos go!")).contains("Go");
        assertThat(dic.canonicas("JavaScript")).doesNotContain("Java");
        assertThat(dic.canonicas("React Native")).contains("React Native").doesNotContain("React");
        assertThat(dic.canonicas("C# e .NET Core")).contains("C#", ".NET");
    }

    @Test
    void separaDiferenciais() {
        Requisitos r = extrator.extrair("""
                Requisitos:
                - Java e Spring Boot
                - SQL
                Diferenciais:
                - Docker
                - AWS
                Benefícios:
                - Vale refeição na AWS Store
                """);
        assertThat(r.obrigatorias()).containsExactlyInAnyOrder("Java", "Spring Boot", "SQL");
        assertThat(r.desejaveis()).containsExactlyInAnyOrder("Docker", "AWS");
    }

    @Test
    void diferencialNaMesmaLinha() {
        Requisitos r = extrator.extrair("Requisitos: Python e Django\nSerá um diferencial: Docker, Kubernetes");
        assertThat(r.obrigatorias()).containsExactlyInAnyOrder("Python", "Django");
        assertThat(r.desejaveis()).containsExactlyInAnyOrder("Docker", "Kubernetes");
    }

    @Test
    void techQueApareceNasDuasSecoesFicaObrigatoria() {
        Requisitos r = extrator.extrair("Requisitos: Java\nDesejável: Java avançado, Kafka");
        assertThat(r.obrigatorias()).containsExactly("Java");
        assertThat(r.desejaveis()).containsExactly("Kafka");
    }
}
