package com.transjobes.leitor.exception;

/** Nota inexistente ou de outro tenant: responde 404 sem revelar qual dos dois. */
public class NotaNaoEncontradaException extends RuntimeException {
    public NotaNaoEncontradaException(Long id) {
        super("Nota fiscal não encontrada: " + id);
    }
}
