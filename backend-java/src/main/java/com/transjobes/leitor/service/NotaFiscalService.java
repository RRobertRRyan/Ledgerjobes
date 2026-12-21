package com.transjobes.leitor.service;

import com.transjobes.leitor.model.NotaFiscal;
import com.transjobes.leitor.model.StatusProcessamento;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.data.domain.Page;

/** Regras de negócio das notas. Toda operação recebe o tenant e só enxerga notas dele. */
public interface NotaFiscalService {
    NotaFiscal salvar(String tenantId, NotaFiscal nota);
    NotaFiscal atualizar(String tenantId, Long id, NotaFiscal nota);
    NotaFiscal buscarPorId(String tenantId, Long id);
    Page<NotaFiscal> pesquisar(String tenantId, String termo, StatusProcessamento status,
                               LocalDate dataInicio, LocalDate dataFim, int pagina, int tamanho);
    Map<String, Object> resumo(String tenantId);
    void excluir(String tenantId, Long id);
    NotaFiscal processarArquivo(String tenantId, String nomeArquivo, String contentType, byte[] conteudo);
}
