package dev.gutubir.radar.ia;

/** Acesso ao Claude. Sem chave configurada, {@link #disponivel()} é false e o app segue sem IA. */
public interface ClienteClaude {

    boolean disponivel();

    /** Uma pergunta, uma resposta em texto. Lança {@link IaException} em erro ou recusa. */
    String texto(String sistema, String usuario, int maxTokens);

    static ClienteClaude desligado() {
        return new ClienteClaude() {
            public boolean disponivel() {
                return false;
            }

            public String texto(String sistema, String usuario, int maxTokens) {
                throw new IaException("IA desligada: configure ANTHROPIC_API_KEY");
            }
        };
    }

    /** Para testes: sempre devolve o mesmo texto. */
    static ClienteClaude fixo(String resposta) {
        return new ClienteClaude() {
            public boolean disponivel() {
                return true;
            }

            public String texto(String sistema, String usuario, int maxTokens) {
                return resposta;
            }
        };
    }
}
