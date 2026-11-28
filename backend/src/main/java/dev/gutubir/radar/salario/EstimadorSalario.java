package dev.gutubir.radar.salario;

import dev.gutubir.radar.coleta.Textos;
import dev.gutubir.radar.vaga.Vaga;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Quanto a vaga paga: o valor escrito na vaga, se houver; senão, a faixa de mercado do nível.
 *
 * <p>Faixas mensais de referência (pesquisa de novembro/2026):
 * <ul>
 * <li>Estágio em TI: bolsa de R$ 1.600 a R$ 2.500 (Indeed: R$ 1.621 a R$ 4.209; Glassdoor ~R$ 1.600-2.200).</li>
 * <li>Trainee em TI: R$ 3.000 a R$ 7.500 (empregos.com.br: média R$ 3.000; programas grandes: R$ 7.500 a
 * R$ 10.000, segundo Na Prática e O Trainee).</li>
 * <li>Júnior CLT: R$ 3.000 a R$ 5.000 (Codi Academy: R$ 3.000-4.500; Pesquisa Código Fonte TV 2026: média
 * R$ 5.060).</li>
 * <li>PJ paga ~40% a mais que CLT na mesma vaga (Codi Academy: 30% a 50%), mas sem 13º, férias e FGTS.</li>
 * </ul>
 */
@Component
public class EstimadorSalario {

    private record Faixa(String nivel, int min, int max, String nota) {}

    private static final Faixa ESTAGIO = new Faixa("Estágio", 1600, 2500,
            "Bolsa de estágio em TI costuma ficar entre R$ 1.600 e R$ 2.500, e pode vir com auxílio-transporte.");
    private static final Faixa TRAINEE = new Faixa("Trainee", 3000, 7500,
            "Trainee paga mais que estágio: é contrato CLT, geralmente para quem está terminando ou acabou a "
                    + "faculdade. Programas de empresas grandes pagam perto do topo da faixa.");
    private static final Faixa JUNIOR = new Faixa("Júnior", 3000, 5000,
            "Desenvolvedor júnior CLT costuma ganhar entre R$ 3.000 e R$ 5.000.");
    private static final Faixa APRENDIZ = new Faixa("Aprendiz", 1000, 1600,
            "Jovem aprendiz costuma receber perto do salário mínimo, proporcional às horas.");

    private static final Pattern VALOR = Pattern.compile(
            "r\\$\\s*(\\d{1,3}(?:\\.\\d{3})+|\\d{3,6})(?:,\\d{2})?(?:\\s*(?:a|ate|-|–|e)\\s*(?:r\\$\\s*)?"
                    + "(\\d{1,3}(?:\\.\\d{3})+|\\d{3,6})(?:,\\d{2})?)?");
    private static final Pattern CONTEXTO_SALARIO = Pattern.compile(
            "(salario|remuneracao|bolsa|faixa salarial|pretensao|ganhos|pagamento mensal)");
    private static final Pattern PJ = Pattern.compile("\\bpj\\b|pessoa juridica");
    private static final Pattern CLT = Pattern.compile("\\bclt\\b|carteira assinada|efetivo");
    private static final Pattern EMPRESA_GRANDE = Pattern.compile(
            "multinacional|grande porte|mil (colaboradores|funcionarios|pessoas)|lider (de|no) mercado|fortune"
                    + "|unicornio|maior(es)? (empresa|banco|varejista)|bolsa de valores|listada na b3");

    public Salario estimar(Vaga v) {
        String desc = Textos.normalizar(v.descricao());
        Salario informado = informado(desc, v);
        if (informado != null) {
            return informado;
        }
        Faixa f = nivel(Textos.normalizar(v.titulo()), desc);
        boolean pj = PJ.matcher(desc + " " + Textos.normalizar(v.titulo())).find() && !CLT.matcher(desc).find()
                && f != ESTAGIO && f != APRENDIZ;
        int min = pj ? redondo(f.min() * 1.4) : f.min();
        int max = pj ? redondo(f.max() * 1.4) : f.max();
        boolean grande = EMPRESA_GRANDE.matcher(desc).find();
        // empresa comum: um pouco acima do meio da faixa; empresa grande: perto do topo
        int sugestao = redondo(min + (max - min) * (grande ? 0.8 : 0.5));
        StringBuilder exp = new StringBuilder("Estimativa de mercado (a vaga não diz o valor). ").append(f.nota());
        if (pj) {
            exp.append(" A vaga é PJ: paga uns 40% a mais que CLT, mas sem 13º, férias e FGTS.");
        }
        if (grande) {
            exp.append(" A descrição indica empresa grande, então a sugestão fica mais perto do topo.");
        }
        return new Salario(min, max, false, f.nivel(), pj, sugestao, exp.toString());
    }

    private Salario informado(String desc, Vaga v) {
        Matcher m = VALOR.matcher(desc);
        while (m.find()) {
            String antes = desc.substring(Math.max(0, m.start() - 50), m.start());
            if (!CONTEXTO_SALARIO.matcher(antes).find()) {
                continue;
            }
            int a = numero(m.group(1));
            int b = m.group(2) == null ? a : numero(m.group(2));
            int min = Math.min(a, b);
            int max = Math.max(a, b);
            if (min < 800 || max > 50_000) {
                continue;
            }
            Faixa f = nivel(Textos.normalizar(v.titulo()), desc);
            int sugestao = min == max ? min : redondo(min + (max - min) * 0.75);
            String exp = min == max ? "Valor informado na própria vaga."
                    : "Faixa informada na própria vaga. A sugestão fica na parte de cima, que ainda está dentro do "
                            + "que eles oferecem.";
            return new Salario(min, max, true, f.nivel(), false, sugestao, exp);
        }
        return null;
    }

    private static Faixa nivel(String titulo, String desc) {
        for (String t : new String[] {titulo, desc}) {
            if (t.matches("(?s).*\\b(estagio|estagiari[oa])\\b.*")) {
                return ESTAGIO;
            }
            if (t.matches("(?s).*\\btrainee\\b.*")) {
                return TRAINEE;
            }
            if (t.matches("(?s).*\\b(jovem )?aprendiz\\b.*")) {
                return APRENDIZ;
            }
            if (t.matches("(?s).*\\b(junior|jr)\\b.*")) {
                return JUNIOR;
            }
        }
        return JUNIOR;
    }

    private static int numero(String s) {
        return Integer.parseInt(s.replace(".", ""));
    }

    private static int redondo(double valor) {
        return (int) Math.round(valor / 100.0) * 100;
    }
}
