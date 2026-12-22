package com.transjobes.leitor.service;

import com.transjobes.leitor.model.ArquivoOriginal;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/**
 * Guarda imutável dos arquivos originais (XML, PDF, imagem): a fonte de verdade das notas.
 * Cada arquivo é identificado pelo seu SHA-256 e isolado por tenant. Um arquivo guardado
 * nunca é sobrescrito nem apagado por esta aplicação; relatórios (como o Excel) apenas
 * apontam para ele pelo hash.
 */
public interface GuardaArquivoOriginalService {
    /**
     * Guarda o arquivo e devolve seu registro. Se o mesmo conteúdo (mesmo SHA-256) já foi
     * guardado para o tenant, devolve o registro existente sem regravar nada.
     */
    ArquivoOriginal guardar(String tenantId, String nomeOriginal, String contentType, byte[] conteudo);

    boolean existe(String tenantId, String sha256);

    Optional<ArquivoOriginal> buscar(String tenantId, String sha256);

    /** Conteúdo do arquivo guardado (somente leitura). */
    byte[] ler(ArquivoOriginal arquivo);

    /** Registros dos hashes informados, indexados pelo hash (ausentes ficam de fora). */
    Map<String, ArquivoOriginal> buscarPorHashes(String tenantId, Collection<String> hashes);
}
