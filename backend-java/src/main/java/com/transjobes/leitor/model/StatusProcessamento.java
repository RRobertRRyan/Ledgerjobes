package com.transjobes.leitor.model;

public enum StatusProcessamento {
    PENDENTE("Pendente"),
    APROVADA("Aprovada"),
    REVISAO_HUMANA("Em Revisão"),
    DUPLICADA("Duplicada"),
    FALHA("Falha");

    private final String descricao;

    StatusProcessamento(String descricao) {
        this.descricao = descricao;
    }

    /** Rótulo legível usado em relatórios. A API continua usando o nome da constante. */
    public String getDescricao() {
        return descricao;
    }
}
