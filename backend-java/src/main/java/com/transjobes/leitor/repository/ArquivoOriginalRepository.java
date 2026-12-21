package com.transjobes.leitor.repository;

import com.transjobes.leitor.model.ArquivoOriginal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArquivoOriginalRepository extends JpaRepository<ArquivoOriginal, Long> {
    Optional<ArquivoOriginal> findByTenantIdAndSha256(String tenantId, String sha256);
    boolean existsByTenantIdAndSha256(String tenantId, String sha256);
    List<ArquivoOriginal> findByTenantIdAndSha256In(String tenantId, Collection<String> sha256);
}
