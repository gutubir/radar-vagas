package dev.gutubir.radar.ia;

public class IaException extends RuntimeException {

    public IaException(String mensagem) {
        super(mensagem);
    }

    public IaException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}
