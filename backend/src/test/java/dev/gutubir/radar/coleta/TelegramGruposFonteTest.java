package dev.gutubir.radar.coleta;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.gutubir.radar.vaga.Vaga;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import tools.jackson.databind.json.JsonMapper;

class TelegramGruposFonteTest {

    static final JsonMapper JSON = JsonMapper.builder().build();

    static String mensagem(String texto, String... links) throws Exception {
        var m = JSON.createObjectNode().put("grupo", "jornadati").put("nomeGrupo", "Comunidade Café Bugado")
                .put("id", 54).put("data", "2026-11-29T12:00:00+00:00").put("texto", texto)
                .put("link", "https://t.me/jornadati/54");
        var l = m.putArray("links");
        for (String s : links) {
            l.add(s);
        }
        return m.toString();
    }

    static List<Vaga> vagas(String texto, String... links) throws Exception {
        return TelegramGruposFonte.vagas(JSON.readTree(mensagem(texto, links)));
    }

    @Test
    void mensagemDeUmaVagaViraVagaComTituloLimpoELinkDaCandidatura() throws Exception {
        List<Vaga> v = vagas("""
                🚨 VAGA 🚨
                💻 *Desenvolvedor\\(a\\) Java Júnior*
                Empresa: Acme Tech
                🌎 #remoto
                Requisitos: Java, Spring Boot
                Entre no nosso grupo: https://t.me/outrogrupo
                Inscreva-se: https://acme.gupy.io/jobs/123
                """, "https://t.me/outrogrupo", "https://acme.gupy.io/jobs/123");

        assertThat(v).hasSize(1);
        Vaga vaga = v.get(0);
        assertThat(vaga.fonte()).isEqualTo("telegram");
        assertThat(vaga.titulo()).isEqualTo("Desenvolvedor(a) Java Júnior");
        assertThat(vaga.empresa()).isEqualTo("Acme Tech");
        assertThat(vaga.url()).isEqualTo("https://acme.gupy.io/jobs/123");
        assertThat(vaga.modelo()).isEqualTo("remoto");
        assertThat(vaga.descricao()).contains("Java, Spring Boot", "Postada no Telegram (Comunidade Café Bugado): "
                + "https://t.me/jornadati/54");
        assertThat(vaga.publicadaEm()).isNotNull();
    }

    @Test
    void semLinkDaVagaUsaOLinkDaMensagemEPegaACidadeDaGrandeFloripa() throws Exception {
        Vaga v = vagas("Estágio em TI - Ambienthe\nPresencial em Florianópolis/SC\nMande o currículo no privado").get(0);
        assertThat(v.url()).isEqualTo("https://t.me/jornadati/54");
        assertThat(v.modelo()).isEqualTo("presencial");
        assertThat(v.cidade()).isEqualTo("Florianópolis");
        assertThat(v.titulo()).isEqualTo("Estágio em TI - Ambienthe");
    }

    @Test
    void listaComVariasVagasViraUmaVagaPorBloco() throws Exception {
        List<Vaga> v = vagas("""
                Confira essas 3 vagas para iniciantes! 📅 Divulgação: 29/11/2026

                🔹 Desenvolvedor Front-end Júnior (Remoto)
                https://empresa1.com/vaga/1

                🔹 Estágio em Desenvolvimento - Híbrido em São José
                https://empresa2.com/vaga/2

                🔹 Analista de QA Jr
                https://empresa3.com/vaga/3
                """);
        assertThat(v).extracting(Vaga::titulo).containsExactly("Desenvolvedor Front-end Júnior (Remoto)",
                "Estágio em Desenvolvimento - Híbrido em São José", "Analista de QA Jr");
        assertThat(v.get(0).modelo()).isEqualTo("remoto");
        assertThat(v.get(1).modelo()).isEqualTo("hibrido");
        assertThat(v.get(1).cidade()).isEqualTo("São José");
        assertThat(v).extracting(Vaga::url).containsExactly("https://empresa1.com/vaga/1",
                "https://empresa2.com/vaga/2", "https://empresa3.com/vaga/3");
    }

    @Test
    void listaNumeradaSemLinhaEmBrancoViraUmaVagaPorItem() throws Exception {
        List<Vaga> v = vagas("""
                🚀 VAGAS DE TECNOLOGIA | NÍVEL JÚNIOR 💻
                📢 Está procurando uma nova oportunidade na área de tecnologia?
                📅 Divulgação: 30/11/2026
                ━━━━━━━━━━━━━━
                🔹 1. Desenvolvedor Backend Java Júnior
                🏢 Empresa: Acme
                🌎 Local: Brasil
                💻 Modalidade: Remoto
                🔗 Inscrição:
                https://acme.gupy.io/jobs/111
                🔹 2. Analista de Desenvolvimento de Software I
                🏢 Empresa: Beta Sistemas
                📍 Local: São José, SC
                💻 Modalidade: Híbrido
                🔗 Inscrição:
                https://beta.com/vagas/222
                🔹 3. Talentos em Tecnologia
                🏢 Empresa: Gama
                ⚠️ Link individual não informado
                🔗 Página de carreiras:
                https://portal.gupy.io/
                """);
        assertThat(v).extracting(Vaga::titulo).containsExactly("Desenvolvedor Backend Java Júnior",
                "Analista de Desenvolvimento de Software I", "Talentos em Tecnologia");
        assertThat(v).extracting(Vaga::empresa).containsExactly("Acme", "Beta Sistemas", "Gama");
        assertThat(v).extracting(Vaga::url).containsExactly("https://acme.gupy.io/jobs/111",
                "https://beta.com/vagas/222", "https://portal.gupy.io/");
        assertThat(v.get(0).modelo()).isEqualTo("remoto");
        assertThat(v.get(1).modelo()).isEqualTo("hibrido");
        assertThat(v.get(1).cidade()).isEqualTo("São José");
        // cada vaga leva só o próprio trecho, não o das outras nem o cabeçalho do post
        assertThat(v.get(0).descricao()).contains("Acme").doesNotContain("Beta Sistemas", "NÍVEL JÚNIOR");
    }

    @Test
    void conversaQueNaoEVagaNaoEntra() throws Exception {
        assertThat(vagas("Bom dia, pessoal! Alguém indica um curso de inglês?")).isEmpty();
        assertThat(vagas("")).isEmpty();
    }

    @Test
    void desligadaSemLoginOuSemGrupos(@TempDir Path home) throws Exception {
        var fonte = new TelegramGruposFonte(home.toString(), () -> "{}");
        assertThat(fonte.ativa()).isFalse();
        Files.createDirectories(home.resolve("dados"));
        Files.writeString(home.resolve("dados/telegram.session"), "x");
        Files.writeString(home.resolve(TelegramGruposFonte.LISTA), "jornadati\n");
        assertThat(fonte.ativa()).as("falta a chave da API no .env").isFalse();
        Files.writeString(home.resolve(".env"), "TELEGRAM_API_ID=1\nTELEGRAM_API_HASH=abc\n");
        assertThat(fonte.ativa()).isTrue();
    }

    @Test
    void buscarLeOJsonDoScriptEUmGrupoComErroSoVaiProLog(@TempDir Path home) throws Exception {
        String saida = "{\"mensagens\":[" + mensagem("Desenvolvedor Java Júnior remoto", "https://x.com/v/1")
                + "],\"erros\":[\"grupoquesumiu: No user has \\\"grupoquesumiu\\\" as username\"]}";
        var fonte = new TelegramGruposFonte(home.toString(), () -> saida);
        assertThat(fonte.buscar()).extracting(Vaga::titulo).containsExactly("Desenvolvedor Java Júnior remoto");

        var semNada = new TelegramGruposFonte(home.toString(),
                () -> "{\"mensagens\":[],\"erros\":[\"jornadati: sem acesso\"]}");
        assertThatThrownBy(semNada::buscar).hasMessageContaining("jornadati: sem acesso");
    }
}
