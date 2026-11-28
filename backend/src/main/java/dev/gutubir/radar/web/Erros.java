package dev.gutubir.radar.web;

import dev.gutubir.radar.coleta.BloqueadoException;
import java.util.Map;
import java.util.NoSuchElementException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Erros viram {"erro": "mensagem"} para a tela mostrar. */
@RestControllerAdvice
public class Erros {

    @ExceptionHandler(NoSuchElementException.class)
    ResponseEntity<Map<String, String>> naoEncontrado(NoSuchElementException e) {
        return corpo(HttpStatus.NOT_FOUND, e.getMessage());
    }

    @ExceptionHandler(BloqueadoException.class)
    ResponseEntity<Map<String, String>> bloqueado(BloqueadoException e) {
        return corpo(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ResponseEntity<Map<String, String>> invalido(IllegalArgumentException e) {
        return corpo(HttpStatus.BAD_REQUEST, e.getMessage());
    }

    private static ResponseEntity<Map<String, String>> corpo(HttpStatus s, String msg) {
        return ResponseEntity.status(s).body(Map.of("erro", msg == null ? s.getReasonPhrase() : msg));
    }
}
