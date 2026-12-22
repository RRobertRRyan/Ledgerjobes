package com.transjobes.leitor.repository;

import com.transjobes.leitor.model.NotaFiscal;
import com.transjobes.leitor.model.StatusProcessamento;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Todas as consultas são isoladas por tenant: nenhuma devolve notas de outra empresa. */
public interface NotaFiscalRepository extends JpaRepository<NotaFiscal, Long> {
    String FILTROS = """
            where n.tenantId = :tenantId
              and (:termo is null or
                lower(coalesce(n.chaveAcesso, '')) like lower(concat('%', :termo, '%')) or
                lower(coalesce(n.cnpjEmitente, '')) like lower(concat('%', :termo, '%')) or
                lower(coalesce(n.fornecedor, '')) like lower(concat('%', :termo, '%')))
              and (:status is null or n.status = :status)
              and (:dataInicio is null or n.dataEmissao >= :dataInicio)
              and (:dataFim is null or n.dataEmissao <= :dataFim)
            """;

    Optional<NotaFiscal> findByIdAndTenantId(Long id, String tenantId);
    Optional<NotaFiscal> findByTenantIdAndChaveAcesso(String tenantId, String chaveAcesso);
    boolean existsByIdAndTenantId(Long id, String tenantId);
    boolean existsByTenantIdAndArquivoSha256(String tenantId, String arquivoSha256);
    long countByTenantId(String tenantId);
    long countByTenantIdAndStatus(String tenantId, StatusProcessamento status);

    @Query("select coalesce(sum(n.valorTotal), 0) from NotaFiscal n where n.tenantId = :tenantId")
    BigDecimal somarValoresTotais(@Param("tenantId") String tenantId);

    @Query("select n from NotaFiscal n " + FILTROS)
    Page<NotaFiscal> pesquisar(@Param("tenantId") String tenantId,
                               @Param("termo") String termo,
                               @Param("status") StatusProcessamento status,
                               @Param("dataInicio") LocalDate dataInicio,
                               @Param("dataFim") LocalDate dataFim,
                               Pageable pageable);

    @Query("select count(n) from NotaFiscal n " + FILTROS)
    long contar(@Param("tenantId") String tenantId,
                @Param("termo") String termo,
                @Param("status") StatusProcessamento status,
                @Param("dataInicio") LocalDate dataInicio,
                @Param("dataFim") LocalDate dataFim);
}
