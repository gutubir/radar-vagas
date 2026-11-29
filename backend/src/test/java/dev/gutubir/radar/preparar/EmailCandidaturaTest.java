package dev.gutubir.radar.preparar;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.perfil.Nivel;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.vaga.Vaga;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class EmailCandidaturaTest {

    static Perfil perfil() {
        Map<String, Nivel> hab = new LinkedHashMap<>();
        hab.put("Java", Nivel.USA);
        hab.put("Spring Boot", Nivel.USA);
        hab.put("SQL", Nivel.BASICO);
        hab.put("Kotlin", Nivel.ESTUDO);
        return new Perfil(
                new Perfil.Contato("Ana Souza", "Florianópolis", "(48) 99999-0000", "ana@exemplo.com",
                        "github.com/ana", "linkedin.com/in/ana"),
                null, null, null,
                List.of(new Perfil.Projeto("Agenda Web", null, "Agenda online", List.of("React"),
                                List.of("github.com/ana/agenda")),
                        new Perfil.Projeto("Radar de Vagas", null, "Coleta vagas", List.of("Java", "Spring Boot"),
                                List.of("github.com/ana/radar"))),
                hab, null, null, null, null);
    }

    static Vaga vaga(String empresa, String descricao, List<String> obrigatorias) {
        return Vaga.nova("gupy", "Desenvolvedor Java Júnior", empresa, "", "", "remoto", "https://x/1", descricao, null)
                .comClassificacao(obrigatorias, List.of("Kotlin"), null, List.of());
    }

    @Test
    void montaAssuntoTextoEAcheODestinatarioNaDescricao() {
        var e = EmailCandidatura.montar(perfil(), vaga("ACME",
                "Requisitos: Java, Spring Boot, SQL e Docker. Envie seu currículo para Vagas@Acme.com.br.",
                List.of("Java", "Spring Boot", "SQL", "Docker")));

        assertThat(e.destinatario()).isEqualTo("Vagas@Acme.com.br");
        assertThat(e.assunto()).isEqualTo("Candidatura - Desenvolvedor Java Júnior - Ana Souza");
        assertThat(e.texto())
                .startsWith("Olá, equipe de Recrutamento da ACME,")
                .contains("Vi a vaga de Desenvolvedor Java Júnior e gostaria de me candidatar.")
                .contains("Java, Spring Boot e SQL")
                .contains("Radar de Vagas (github.com/ana/radar)")
                .contains("currículo em anexo")
                .endsWith("Ana Souza\n(48) 99999-0000 · linkedin.com/in/ana · github.com/ana");
        assertThat(e.anexo()).isEqualTo("Curriculo Ana Souza.pdf");
    }

    @Test
    void cargoSemEnfeitesDoAnuncio() {
        assertThat(EmailCandidatura.cargo("[Remoto] Dev java junior - DB1", "")).isEqualTo("Dev java junior - DB1");
        assertThat(EmailCandidatura.cargo("Desenvolvedor de Software Junior - Trabalho Remoto | REF#307842", "BairesDev"))
                .isEqualTo("Desenvolvedor de Software Junior - Trabalho Remoto");
        assertThat(EmailCandidatura.cargo("Desenvolvedor Back-end Jr. ✨🚀", "Smart NX")).isEqualTo("Desenvolvedor Back-end Jr.");
        assertThat(EmailCandidatura.cargo("Estágio em Desenvolvimento de Hardware e IoT | Muaeté", "MUAETÉ"))
                .isEqualTo("Estágio em Desenvolvimento de Hardware e IoT");
    }

    @Test
    void naoCitaTecnologiaQueAindaEstaEstudando() {
        var e = EmailCandidatura.montar(perfil(), vaga("ACME", "Kotlin e Java.", List.of("Kotlin", "Java")));
        assertThat(e.texto()).doesNotContain("Kotlin").contains("experiência com Java");
    }

    @Test
    void semEmpresaOuEmailFicaGenerico() {
        var e = EmailCandidatura.montar(perfil(), vaga("Empresa não informada", "Sem contato.", List.of("PHP")));
        assertThat(e.destinatario()).isNull();
        assertThat(e.texto()).startsWith("Olá,\n").doesNotContain("experiência com");
    }
}
