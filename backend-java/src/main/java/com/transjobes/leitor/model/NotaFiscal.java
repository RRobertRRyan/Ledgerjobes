package com.transjobes.leitor.model;

import com.fasterxml.jackson.annotation.JsonManagedReference;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import org.hibernate.annotations.BatchSize;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "notas_fiscais", uniqueConstraints = {
        @UniqueConstraint(name = "uk_nota_chave_acesso", columnNames = "chave_acesso")
})
public class NotaFiscal {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chave_acesso", length = 44, unique = true)
    private String chaveAcesso;

    @Column(length = 14)
    private String cnpjEmitente;

    private String fornecedor;

    @Column(precision = 15, scale = 2)
    private BigDecimal valorTotal;

    private LocalDate dataEmissao;

    private String arquivoNome;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private StatusProcessamento status = StatusProcessamento.PENDENTE;

    @OneToMany(mappedBy = "notaFiscal", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 100)
    @JsonManagedReference
    private List<ItemNota> itens = new ArrayList<>();

    /** Mensagens de validação geradas na leitura do arquivo (não persistidas). */
    @Transient
    private List<String> alertas = new ArrayList<>();

    public NotaFiscal() {
    }

    public NotaFiscal(String chaveAcesso, String cnpjEmitente, String fornecedor,
                      BigDecimal valorTotal, LocalDate dataEmissao,
                      StatusProcessamento status, List<ItemNota> itens) {
        this.chaveAcesso = chaveAcesso;
        this.cnpjEmitente = cnpjEmitente;
        this.fornecedor = fornecedor;
        this.valorTotal = valorTotal;
        this.dataEmissao = dataEmissao;
        this.status = status == null ? StatusProcessamento.PENDENTE : status;
        setItens(itens);
    }

    public void setItens(List<ItemNota> itens) {
        this.itens.clear();
        if (itens != null) {
            itens.forEach(this::addItem);
        }
    }

    public void addItem(ItemNota item) {
        if (item != null) {
            item.setNotaFiscal(this);
            itens.add(item);
        }
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getChaveAcesso() { return chaveAcesso; }
    public void setChaveAcesso(String chaveAcesso) { this.chaveAcesso = chaveAcesso; }
    public String getCnpjEmitente() { return cnpjEmitente; }
    public void setCnpjEmitente(String cnpjEmitente) { this.cnpjEmitente = cnpjEmitente; }
    public String getFornecedor() { return fornecedor; }
    public void setFornecedor(String fornecedor) { this.fornecedor = fornecedor; }
    public BigDecimal getValorTotal() { return valorTotal; }
    public void setValorTotal(BigDecimal valorTotal) { this.valorTotal = valorTotal; }
    public LocalDate getDataEmissao() { return dataEmissao; }
    public void setDataEmissao(LocalDate dataEmissao) { this.dataEmissao = dataEmissao; }
    public String getArquivoNome() { return arquivoNome; }
    public void setArquivoNome(String arquivoNome) { this.arquivoNome = arquivoNome; }
    public StatusProcessamento getStatus() { return status; }
    public void setStatus(StatusProcessamento status) { this.status = status; }
    public List<ItemNota> getItens() { return itens; }
    public List<String> getAlertas() { return alertas; }
    public void setAlertas(List<String> alertas) { this.alertas = alertas == null ? new ArrayList<>() : new ArrayList<>(alertas); }
    public void addAlerta(String alerta) { this.alertas.add(alerta); }
}
