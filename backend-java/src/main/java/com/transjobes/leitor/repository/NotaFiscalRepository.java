package com.transjobes.leitor.repository;

import com.transjobes.leitor.model.NotaFiscal;
import com.transjobes.leitor.model.StatusProcessamento;
import java.util.Optional;
import java.math.BigDecimal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotaFiscalRepository extends JpaRepository<NotaFiscal, Long> {
    Optional<NotaFiscal> findByChaveAcesso(String chaveAcesso);
    long countByStatus(StatusProcessamento status);

    @Query("select coalesce(sum(n.valorTotal), 0) from NotaFiscal n")
    BigDecimal somarValoresTotais();

    @Query("""
            select distinct n from NotaFiscal n
            where (:termo is null or
              lower(coalesce(n.chaveAcesso, '')) like lower(concat('%', :termo, '%')) or
              lower(coalesce(n.cnpjEmitente, '')) like lower(concat('%', :termo, '%')) or
              lower(coalesce(n.fornecedor, '')) like lower(concat('%', :termo, '%')))
              and (:status is null or n.status = :status)
            """)
    Page<NotaFiscal> pesquisar(@Param("termo") String termo,
                               @Param("status") StatusProcessamento status,
                               Pageable pageable);
}
