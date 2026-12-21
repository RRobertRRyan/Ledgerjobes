package com.transjobes.leitor.service;

import com.transjobes.leitor.model.NotaFiscal;
import com.transjobes.leitor.model.StatusProcessamento;
import org.springframework.data.domain.Page;
import java.util.Map;

public interface NotaFiscalService {
    NotaFiscal salvar(NotaFiscal nota);
    NotaFiscal atualizar(Long id, NotaFiscal nota);
    NotaFiscal buscarPorId(Long id);
    Page<NotaFiscal> pesquisar(String termo, StatusProcessamento status, int pagina, int tamanho);
    Map<String, Object> resumo();
    void excluir(Long id);
    NotaFiscal processarArquivo(String nomeArquivo, String contentType, byte[] conteudo);
}
