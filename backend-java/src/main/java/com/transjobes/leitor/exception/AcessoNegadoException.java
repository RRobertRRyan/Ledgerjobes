package com.transjobes.leitor.exception;

/** O perfil do usuário não permite a operação (HTTP 403). */
public class AcessoNegadoException extends RuntimeException {
    public AcessoNegadoException(String message) {
        super(message);
    }
}
