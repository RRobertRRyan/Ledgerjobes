package com.transjobes.leitor.service;

import com.transjobes.leitor.exception.NotaInvalidaException;
import com.transjobes.leitor.model.ArquivoOriginal;
import com.transjobes.leitor.repository.ArquivoOriginalRepository;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class GuardaArquivoOriginalServiceImpl implements GuardaArquivoOriginalService {
    private static final Logger log = LoggerFactory.getLogger(GuardaArquivoOriginalServiceImpl.class);

    private final ArquivoOriginalRepository repository;
    private final Path diretorioBase;

    public GuardaArquivoOriginalServiceImpl(ArquivoOriginalRepository repository,
                                            @Value("${app.guarda.diretorio}") String diretorio) {
        this.repository = repository;
        this.diretorioBase = Path.of(diretorio).toAbsolutePath().normalize();
    }

    @Override
    @Transactional
    public ArquivoOriginal guardar(String tenantId, String nomeOriginal, String contentType, byte[] conteudo) {
        String sha256 = sha256(conteudo);
        var existente = repository.findByTenantIdAndSha256(tenantId, sha256);
        if (existente.isPresent()) {
            return existente.get();
        }

        ArquivoOriginal.Tipo tipo = detectarTipo(nomeOriginal, contentType);
        // <tenant>/<2 primeiros caracteres do hash>/<hash>.<ext>: evita pastas com milhares de arquivos.
        Path relativo = Path.of(tenantId, sha256.substring(0, 2), sha256 + "." + extensao(nomeOriginal, tipo));
        Path destino = diretorioBase.resolve(relativo).normalize();
        if (!destino.startsWith(diretorioBase)) {
            throw new NotaInvalidaException("Caminho de armazenamento inválido.");
        }

        try {
            if (Files.exists(destino)) {
                // Já está no disco (ex.: registro perdido): confere a integridade em vez de sobrescrever.
                if (!sha256(Files.readAllBytes(destino)).equals(sha256)) {
                    throw new IllegalStateException("Arquivo guardado diverge do hash esperado: " + relativo);
                }
            } else {
                Files.createDirectories(destino.getParent());
                Path temporario = Files.createTempFile(destino.getParent(), ".recebendo-", ".tmp");
                Files.write(temporario, conteudo);
                Files.move(temporario, destino, StandardCopyOption.ATOMIC_MOVE);
                if (!destino.toFile().setReadOnly()) {
                    log.warn("Não foi possível marcar como somente leitura: {}", destino);
                }
            }
        } catch (IOException exception) {
            throw new UncheckedIOException("Falha ao guardar o arquivo original.", exception);
        }

        String nome = nomeOriginal == null || nomeOriginal.isBlank() ? "arquivo" : nomeOriginal;
        return repository.save(new ArquivoOriginal(tenantId, sha256, tipo, nome, contentType,
                conteudo.length, relativo.toString().replace('\\', '/')));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean existe(String tenantId, String sha256) {
        return sha256 != null && repository.existsByTenantIdAndSha256(tenantId, sha256);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ArquivoOriginal> buscar(String tenantId, String sha256) {
        return sha256 == null ? Optional.empty() : repository.findByTenantIdAndSha256(tenantId, sha256);
    }

    @Override
    public byte[] ler(ArquivoOriginal arquivo) {
        Path caminho = diretorioBase.resolve(arquivo.getCaminhoRelativo()).normalize();
        if (!caminho.startsWith(diretorioBase)) {
            throw new IllegalStateException("Caminho de armazenamento inválido.");
        }
        try {
            return Files.readAllBytes(caminho);
        } catch (IOException exception) {
            throw new UncheckedIOException("Falha ao ler o arquivo original.", exception);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, ArquivoOriginal> buscarPorHashes(String tenantId, Collection<String> hashes) {
        if (hashes.isEmpty()) {
            return Map.of();
        }
        return repository.findByTenantIdAndSha256In(tenantId, hashes).stream()
                .collect(Collectors.toMap(ArquivoOriginal::getSha256, Function.identity()));
    }

    static String sha256(byte[] conteudo) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(conteudo));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 indisponível na JVM.", exception);
        }
    }

    private ArquivoOriginal.Tipo detectarTipo(String nome, String contentType) {
        String n = nome == null ? "" : nome.toLowerCase(Locale.ROOT);
        String ct = contentType == null ? "" : contentType.toLowerCase(Locale.ROOT);
        if (n.endsWith(".xml") || ct.contains("xml")) {
            return ArquivoOriginal.Tipo.XML;
        }
        if (n.endsWith(".pdf") || ct.contains("pdf")) {
            return ArquivoOriginal.Tipo.PDF;
        }
        return ArquivoOriginal.Tipo.IMAGEM;
    }

    private String extensao(String nome, ArquivoOriginal.Tipo tipo) {
        return switch (tipo) {
            case XML -> "xml";
            case PDF -> "pdf";
            case IMAGEM -> {
                String n = nome == null ? "" : nome.toLowerCase(Locale.ROOT);
                String ext = n.contains(".") ? n.substring(n.lastIndexOf('.') + 1) : "";
                yield ext.matches("png|jpe?g|webp|tiff?") ? ext : "img";
            }
        };
    }
}
