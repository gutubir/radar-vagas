package dev.gutubir.radar.vaga;

/**
 * Da vaga encontrada até a resposta da empresa. As etapas depois de CANDIDATADO ficam na lista "Já me candidatei".
 * ENCERRADA: o Radar viu que a empresa tirou a vaga do ar antes de você se candidatar.
 */
public enum Status {
    NOVA, PREPARADA, CANDIDATADO, TESTE, ENTREVISTA, PROPOSTA, RECUSADO, DESCARTADA, ENCERRADA;

    /** Já mandou o currículo: a vaga sai das listas de busca. */
    public boolean candidatura() {
        return this == CANDIDATADO || this == TESTE || this == ENTREVISTA || this == PROPOSTA || this == RECUSADO;
    }
}
