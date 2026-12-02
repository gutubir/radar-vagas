package dev.gutubir.radar.preparar;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.ia.ClienteClaude;
import dev.gutubir.radar.perfil.Perfil;
import dev.gutubir.radar.perfil.PerfilLoader;
import dev.gutubir.radar.tech.DicionarioTech;
import dev.gutubir.radar.vaga.Vaga;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import dev.gutubir.radar.salario.EstimadorSalario;
import java.util.List;
import org.junit.jupiter.api.Test;

class PreparoTest {

    Perfil perfil = PerfilLoader.carregar(Path.of("../perfil.yaml"));
    DicionarioTech dic = new DicionarioTech();
    ChecagemVerdade checagem = new ChecagemVerdade(dic);
    ClienteClaude semIa = ClienteClaude.desligado();

    Vaga vagaJava = Vaga.nova("gupy", "Desenvolvedor Java Júnior", "ACME", "", "", "remoto", "https://acme.gupy.io/job/1",
            "Sobre a ACME: fazemos software de logística.\nRequisitos:\n- Java\n- Spring Boot\n- PostgreSQL\n"
                    + "Diferenciais:\n- Docker",
            null).comClassificacao(List.of("Java", "Spring Boot", "PostgreSQL"), List.of("Docker"), null, List.of());

    @Test
    void checagemAchaTecnologiaForaDoPerfil() {
        assertThat(checagem.verificar("Experiência com Java, Kubernetes e React", perfil))
                .containsExactly("Kubernetes");
        assertThat(checagem.verificar("Java, Spring Boot e Python", perfil)).isEmpty();
    }

    @Test
    void curriculoDeterministicoPriorizaOQueAVagaPede() {
        CurriculoAdaptado cv = new MontadorCurriculo(semIa, checagem).montar(perfil, vagaJava);

        List<String> nomes = cv.habilidades().stream().map(CurriculoAdaptado.Habilidade::nome).toList();
        assertThat(nomes.indexOf("Java")).isLessThan(nomes.indexOf("Python"));
        assertThat(nomes).contains("Spring Boot").doesNotContain("GLPI");
        assertThat(cv.projetos().get(0).nome()).isEqualTo("Controle de Estoque");
        assertThat(cv.avisos()).isEmpty();
        assertThat(cv.usouIa()).isFalse();
    }

    Perfil comEstudos() {
        var hab = new java.util.LinkedHashMap<>(perfil.habilidades());
        hab.put("C#", dev.gutubir.radar.perfil.Nivel.ESTUDO);
        hab.put("Go", dev.gutubir.radar.perfil.Nivel.ESTUDO);
        return new Perfil(perfil.contato(), perfil.resumo(), perfil.formacao(), perfil.experiencias(), perfil.projetos(),
                hab, perfil.idiomas(), perfil.complementares(), perfil.respostas(), perfil.gupy());
    }

    @Test
    void emEstudoSoEntraNoCurriculoQuandoAVagaPede() {
        Vaga vagaCsharp = Vaga.nova("gupy", "Desenvolvedor .NET Júnior", "ACME", "", "", "remoto",
                "https://acme.gupy.io/job/2", "Requisitos: C#, SQL", null)
                .comClassificacao(List.of("C#", "SQL"), List.of(), null, List.of());
        var montador = new MontadorCurriculo(semIa, checagem);

        List<String> paraCsharp = montador.montar(comEstudos(), vagaCsharp).habilidades().stream()
                .map(CurriculoAdaptado.Habilidade::nome).toList();
        assertThat(paraCsharp).contains("C#", "Java").doesNotContain("Go");

        List<String> paraJava = montador.montar(comEstudos(), vagaJava).habilidades().stream()
                .map(CurriculoAdaptado.Habilidade::nome).toList();
        assertThat(paraJava).contains("Java", "Python").doesNotContain("C#", "Go");
    }

    @Test
    void iaNaoPodeCitarOQueEstaEmEstudoSeAVagaNaoPede() {
        ClienteClaude falsa = ClienteClaude.fixo("""
                {"resumo": "Dev Java, estudando Go.", "experiencias": {}, "projetos": {}}
                """);
        CurriculoAdaptado cv = new MontadorCurriculo(falsa, checagem).montar(comEstudos(), vagaJava);
        assertThat(cv.resumo()).doesNotContain("Go");
        assertThat(cv.avisos()).anyMatch(a -> a.contains("Go"));
    }

    @Test
    void textoDaIaComTecnologiaInventadaEhDescartado() {
        ClienteClaude falsa = ClienteClaude.fixo("""
                {"resumo": "Dev com experiência em Java, Spring Boot e Kubernetes.",
                 "experiencias": {"0": ["Atendimento a usuários com Java"]},
                 "projetos": {"0": "API REST em Java com PostgreSQL e Docker."}}
                """);
        CurriculoAdaptado cv = new MontadorCurriculo(falsa, checagem).montar(perfil, vagaJava);

        assertThat(cv.resumo()).doesNotContain("Kubernetes").isEqualTo(perfil.resumo());
        assertThat(cv.avisos()).anyMatch(a -> a.contains("Kubernetes"));
        assertThat(cv.projetos().get(0).descricao()).isEqualTo("API REST em Java com PostgreSQL e Docker.");
        assertThat(cv.usouIa()).isTrue();
    }

    @Test
    void nomeDoPdfNaoTemAEmpresa() {
        // o recrutador vê o nome do arquivo: não pode parecer feito só para aquela vaga
        assertThat(PreparoService.nomePdf(perfil)).isEqualTo("Curriculo Rafael da Silva Gutubir.pdf");
    }

    @Test
    void pastaDoCurriculoTemEmpresaECargoParaVoceAcharSemEmoji() {
        Vaga v = Vaga.nova("gupy", "Trainee de Qualidade (QA / Testes)", "VENHA SER #SANGUELARANJA 🧡🚀", "", "",
                "remoto", "https://x/1", "", null);
        assertThat(PreparoService.pastaCurriculo(v))
                .isEqualTo("VENHA SER SANGUELARANJA - Trainee de Qualidade (QA Testes)");
    }

    @Test
    void pdfEhGerado() {
        CurriculoAdaptado cv = new MontadorCurriculo(semIa, checagem).montar(perfil, vagaJava);
        byte[] pdf = new RenderizadorPdf().gerar(cv);
        assertThat(new String(pdf, 0, 4, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF");
        assertThat(pdf.length).isGreaterThan(2000);
    }

    @Test
    void semIaRespostasMarcamOQueFalta() {
        List<Resposta> rs = new EscritorRespostas(semIa, checagem, new EstimadorSalario()).padrao(perfil, vagaJava);
        // perfil sem pretensão: a resposta usa a sugestão do Radar para esta vaga e avisa de onde veio
        Resposta salario = rs.stream().filter(r -> r.pergunta().toLowerCase().contains("salar")).findFirst()
                .orElseThrow();
        assertThat(salario.texto()).contains("R$ ").doesNotContain("[COMPLETAR");
        assertThat(salario.avisos()).anyMatch(a -> a.contains("sugerido pelo Radar"));
        // perfil de teste: início "Imediato", disponibilidade "Integral"
        assertThat(rs.stream().filter(r -> r.pergunta().contains("disponibilidade")).findFirst().orElseThrow().texto())
                .isEqualTo("Início: imediato. Horário: integral.");
        Resposta empresa = rs.stream().filter(r -> r.pergunta().contains("trabalhar na ACME")).findFirst()
                .orElseThrow();
        assertThat(empresa.texto()).contains("ACME");
    }

    @Test
    void semIaOFaleSobreVoceEOProjetoSeguemAVaga() {
        EscritorRespostas escritor = new EscritorRespostas(semIa, checagem, new EstimadorSalario());
        Vaga vagaReact = Vaga.nova("gupy", "Desenvolvedor Front-end Júnior", "Beta", "", "", "remoto",
                "https://beta.gupy.io/job/2", "Requisitos:\n- React\n- JavaScript\n- CSS", null)
                .comClassificacao(List.of("React", "JavaScript", "CSS"), List.of(), null, List.of());

        Resposta sobreJava = escritor.padrao(perfil, vagaJava).get(0);
        Resposta sobreReact = escritor.padrao(perfil, vagaReact).get(0);

        assertThat(sobreJava.texto()).startsWith(perfil.resumo().strip())
                .contains("Para a vaga de Desenvolvedor Java Júnior").contains("Java");
        assertThat(sobreReact.texto()).contains("Para a vaga de Desenvolvedor Front-end Júnior").contains("React");
        assertThat(sobreJava.texto()).isNotEqualTo(sobreReact.texto());

    }

    @Test
    void semIaOProjetoDeOrgulhoEOMaisProximoDaVaga() {
        EscritorRespostas escritor = new EscritorRespostas(semIa, checagem, new EstimadorSalario());
        Vaga vagaPython = Vaga.nova("gupy", "Desenvolvedor Python Júnior", "Beta", "", "", "remoto",
                "https://beta.gupy.io/job/4", "Requisitos:\n- Python\n- FastAPI", null)
                .comClassificacao(List.of("Python", "FastAPI"), List.of(), null, List.of());

        String orgulhoJava = escritor.padrao(perfil, vagaJava).get(2).texto();
        String orgulhoPython = escritor.padrao(perfil, vagaPython).get(2).texto();

        assertThat(orgulhoJava).contains("Controle de Estoque");
        assertThat(orgulhoPython).contains("Helpdesk Recorder");
    }

    @Test
    void oQueEstaEmEstudoNaoViraExperienciaNasRespostas() {
        Vaga vagaCsharp = Vaga.nova("gupy", "Desenvolvedor C# Júnior", "Beta", "", "", "remoto",
                "https://beta.gupy.io/job/3", "Requisitos:\n- C#\n- SQL", null)
                .comClassificacao(List.of("C#", "SQL"), List.of(), null, List.of());

        List<Resposta> rs = new EscritorRespostas(semIa, checagem, new EstimadorSalario()).padrao(perfil, vagaCsharp);

        // o título da vaga pode citar C#, mas ele não "já trabalha" com isso
        assertThat(rs.get(0).texto()).contains("já trabalho com SQL,").doesNotContain("com C#");
        assertThat(rs.get(1).texto()).contains("A vaga pede SQL,").doesNotContain("C#, SQL");
    }

    @Test
    void aIaEscreveOCurriculoNaPrimeiraPessoa() {
        assertThat(MontadorCurriculo.SISTEMA).contains("primeira pessoa").doesNotContain("sem \"eu\"");
    }
}
