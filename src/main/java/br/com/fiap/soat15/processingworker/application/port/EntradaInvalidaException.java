package br.com.fiap.soat15.processingworker.application.port;

import java.io.IOException;

public class EntradaInvalidaException extends IOException {
    public EntradaInvalidaException(String mensagem) {
        super(mensagem);
    }
}
