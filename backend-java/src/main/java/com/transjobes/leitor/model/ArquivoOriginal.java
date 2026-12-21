package com.transjobes.leitor.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;

/**
 * Registro imutável de um arquivo original recebido (XML, PDF ou imagem).
 * Os bytes ficam no disco; aqui ficam os metadados e o SHA-256, que é a identidade do arquivo.
 * Não há setters: depois de criado, o registro nunca é alterado.
 */
@Entity
@Table(name = "arquivos_originais", uniqueConstraints = {
        @UniqueConstraint(name = "uk_arquivo_tenant_sha", columnNames = {"tenant_id", "sha256"})
})
public class ArquivoOriginal {
    public enum Tipo { XML, PDF, IMAGEM }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", length = 64, nullable = false, updatable = false)
    private String tenantId;

    @Column(length = 64, nullable = false, updatable = false)
    private String sha256;

    @Enumerated(EnumType.STRING)
    @Column(length = 10, nullable = false, updatable = false)
    private Tipo tipo;

    @Column(nullable = false, updatable = false)
    private String nomeOriginal;

    @Column(updatable = false)
    private String contentType;

    @Column(nullable = false, updatable = false)
    private long tamanhoBytes;

    @Column(nullable = false, updatable = false)
    private String caminhoRelativo;

    @Column(nullable = false, updatable = false)
    private Instant recebidoEm;

    protected ArquivoOriginal() {
        // exigido pela JPA
    }

    public ArquivoOriginal(String tenantId, String sha256, Tipo tipo, String nomeOriginal,
                           String contentType, long tamanhoBytes, String caminhoRelativo) {
        this.tenantId = tenantId;
        this.sha256 = sha256;
        this.tipo = tipo;
        this.nomeOriginal = nomeOriginal;
        this.contentType = contentType;
        this.tamanhoBytes = tamanhoBytes;
        this.caminhoRelativo = caminhoRelativo;
        this.recebidoEm = Instant.now();
    }

    public Long getId() { return id; }
    public String getTenantId() { return tenantId; }
    public String getSha256() { return sha256; }
    public Tipo getTipo() { return tipo; }
    public String getNomeOriginal() { return nomeOriginal; }
    public String getContentType() { return contentType; }
    public long getTamanhoBytes() { return tamanhoBytes; }
    public String getCaminhoRelativo() { return caminhoRelativo; }
    public Instant getRecebidoEm() { return recebidoEm; }
}
