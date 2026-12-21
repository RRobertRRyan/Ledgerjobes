package com.transjobes.leitor.exception;

/** A exportação pedida passa do limite de linhas configurado (HTTP 413). */
public class LimiteExportacaoExcedidoException extends RuntimeException {
    public LimiteExportacaoExcedidoException(String message) {
        super(message);
    }
}
