package dev.gutubir.radar.salario;

/**
 * Faixa salarial mensal (R$) de uma vaga.
 *
 * @param informado a própria vaga diz o valor; false = estimativa de mercado pelo nível
 * @param nivel "Estágio", "Trainee", "Júnior" ou "Aprendiz"
 * @param pj a estimativa considerou contrato PJ (só quando a vaga não fala em CLT)
 * @param sugestao pretensão sugerida, em R$ redondos (múltiplo de 100)
 */
public record Salario(int min, int max, boolean informado, String nivel, boolean pj, int sugestao,
        String explicacao) {}
