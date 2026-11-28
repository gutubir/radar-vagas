package dev.gutubir.radar.salario;

import static org.assertj.core.api.Assertions.assertThat;

import dev.gutubir.radar.vaga.Vaga;
import org.junit.jupiter.api.Test;

class EstimadorSalarioTest {

    EstimadorSalario est = new EstimadorSalario();

    static Vaga v(String titulo, String descricao) {
        return Vaga.nova("remotar", titulo, "Empresa", "", "", "remoto", "https://x/" + titulo.hashCode(), descricao, null);
    }

    @Test
    void salarioInformadoNaVagaTemPrioridade() {
        Salario s = est.estimar(v("Desenvolvedor Júnior", "Benefícios: VR de R$ 600.\nSalário: R$ 3.500,00 a R$ 4.200,00 (CLT)"));
        assertThat(s.informado()).isTrue();
        assertThat(s.min()).isEqualTo(3500);
        assertThat(s.max()).isEqualTo(4200);
        assertThat(s.sugestao()).isBetween(3500, 4200);
    }

    @Test
    void valorSoltoSemPalavraDeSalarioNaoConta() {
        // "R$ 600" de vale-refeição não é salário
        Salario s = est.estimar(v("Desenvolvedor Júnior", "Vale-refeição de R$ 600 por mês."));
        assertThat(s.informado()).isFalse();
    }

    @Test
    void bolsaDeEstagioInformada() {
        Salario s = est.estimar(v("Estágio em Desenvolvimento", "Bolsa-auxílio de R$ 1.800 + VT"));
        assertThat(s.informado()).isTrue();
        assertThat(s.min()).isEqualTo(1800);
        assertThat(s.max()).isEqualTo(1800);
        assertThat(s.sugestao()).isEqualTo(1800);
    }

    @Test
    void estimativaPorNivelQuandoAVagaNaoDiz() {
        Salario estagio = est.estimar(v("Estágio em Desenvolvimento", "Estágio."));
        Salario trainee = est.estimar(v("Trainee de Qualidade (QA / Testes)", "Programa de trainee."));
        Salario junior = est.estimar(v("Desenvolvedor Java Júnior", "Vaga CLT."));

        assertThat(estagio.informado()).isFalse();
        assertThat(estagio.nivel()).isEqualTo("Estágio");
        assertThat(trainee.nivel()).isEqualTo("Trainee");
        assertThat(junior.nivel()).isEqualTo("Júnior");
        // trainee paga mais que estágio, e a sugestão fica dentro da faixa
        assertThat(trainee.min()).isGreaterThan(estagio.max());
        for (Salario s : new Salario[] {estagio, trainee, junior}) {
            assertThat(s.sugestao()).isBetween(s.min(), s.max());
            assertThat(s.sugestao() % 100).isZero();
            assertThat(s.explicacao()).isNotBlank();
        }
    }

    @Test
    void pjPagaMaisQueClt() {
        Salario clt = est.estimar(v("Desenvolvedor Júnior", "Contratação CLT."));
        Salario pj = est.estimar(v("Desenvolvedor Júnior", "Contratação PJ."));
        assertThat(pj.min()).isGreaterThan(clt.min());
        assertThat(pj.explicacao()).contains("PJ");
        // vaga que aceita os dois fica no CLT
        assertThat(est.estimar(v("Desenvolvedor Júnior", "Etiquetas: PJ, CLT")).min()).isEqualTo(clt.min());
    }

    @Test
    void empresaGrandeSugereValorMaisAlto() {
        Salario comum = est.estimar(v("Desenvolvedor Júnior", "Vaga CLT."));
        Salario grande = est.estimar(v("Desenvolvedor Júnior", "Somos uma multinacional com mais de 10 mil colaboradores."));
        assertThat(grande.sugestao()).isGreaterThan(comum.sugestao());
    }
}
