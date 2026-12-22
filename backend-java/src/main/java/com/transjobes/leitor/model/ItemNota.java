package com.transjobes.leitor.model;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;

@Entity
@Table(name = "itens_nota")
public class ItemNota {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    // O cliente nunca escolhe qual linha do banco é gravada (evita IDOR/merge de itens de outro tenant).
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Long id;

    @Column(nullable = false)
    private String descricao;

    @Column(precision = 15, scale = 4)
    private BigDecimal quantidade;

    @Column(precision = 15, scale = 4)
    private BigDecimal valorUnitario;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal valorTotal;

    @ManyToOne
    @JoinColumn(name = "nota_fiscal_id")
    @JsonBackReference
    private NotaFiscal notaFiscal;

    public ItemNota() {
    }

    public ItemNota(String descricao, BigDecimal quantidade, BigDecimal valorUnitario, BigDecimal valorTotal) {
        this.descricao = descricao;
        this.quantidade = quantidade;
        this.valorUnitario = valorUnitario;
        this.valorTotal = valorTotal;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getDescricao() { return descricao; }
    public void setDescricao(String descricao) { this.descricao = descricao; }
    public BigDecimal getQuantidade() { return quantidade; }
    public void setQuantidade(BigDecimal quantidade) { this.quantidade = quantidade; }
    public BigDecimal getValorUnitario() { return valorUnitario; }
    public void setValorUnitario(BigDecimal valorUnitario) { this.valorUnitario = valorUnitario; }
    public BigDecimal getValorTotal() { return valorTotal; }
    public void setValorTotal(BigDecimal valorTotal) { this.valorTotal = valorTotal; }
    public NotaFiscal getNotaFiscal() { return notaFiscal; }
    public void setNotaFiscal(NotaFiscal notaFiscal) { this.notaFiscal = notaFiscal; }
}
