package com.transjobes.leitor.controller;

import com.transjobes.leitor.config.ContextoUsuario;
import com.transjobes.leitor.dto.FiltroExportacaoDTO;
import com.transjobes.leitor.model.NotaFiscal;
import com.transjobes.leitor.model.StatusProcessamento;
import com.transjobes.leitor.service.ExportacaoExcelService;
import com.transjobes.leitor.service.NotaFiscalService;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * Rotas REST das notas. O parâmetro {@link ContextoUsuario} é preenchido pelos cabeçalhos
 * X-Tenant-Id / X-Usuario-Id / X-Perfil e isola cada empresa (tenant).
 */
@RestController
@RequestMapping("/api/notas")
public class NotaFiscalController {
    private static final DateTimeFormatter FORMATO_NOME_ARQUIVO = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm");

    private final NotaFiscalService service;
    private final ExportacaoExcelService exportacao;

    public NotaFiscalController(NotaFiscalService service, ExportacaoExcelService exportacao) {
        this.service = service;
        this.exportacao = exportacao;
    }

    @GetMapping
    public Page<NotaFiscal> listar(ContextoUsuario contexto,
                                   @RequestParam(defaultValue = "") String termo,
                                   @RequestParam(required = false) StatusProcessamento status,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
                                   @RequestParam(defaultValue = "0") int pagina,
                                   @RequestParam(defaultValue = "10") int tamanho) {
        return service.pesquisar(contexto.tenantId(), termo, status, dataInicio, dataFim, pagina, tamanho);
    }

    @GetMapping("/pesquisa")
    public Page<NotaFiscal> pesquisar(ContextoUsuario contexto,
                                      @RequestParam(defaultValue = "") String termo,
                                      @RequestParam(required = false) StatusProcessamento status,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
                                      @RequestParam(defaultValue = "0") int pagina,
                                      @RequestParam(defaultValue = "10") int tamanho) {
        return service.pesquisar(contexto.tenantId(), termo, status, dataInicio, dataFim, pagina, tamanho);
    }

    /**
     * Exporta as notas filtradas para .xlsx (relatório de conferência).
     * 200 = arquivo · 204 = nenhuma nota com esses filtros · 400 = filtros inválidos ·
     * 403 = perfil sem permissão · 413 = acima do limite de linhas.
     */
    @GetMapping("/exportar")
    public ResponseEntity<StreamingResponseBody> exportar(ContextoUsuario contexto,
                                                          @ModelAttribute FiltroExportacaoDTO filtro) {
        long total = exportacao.prepararExportacao(filtro, contexto);
        if (total == 0) {
            return ResponseEntity.noContent().build();
        }
        String nomeArquivo = "notas-fiscais-"
                + LocalDateTime.now(ZoneId.of("America/Sao_Paulo")).format(FORMATO_NOME_ARQUIVO) + ".xlsx";
        StreamingResponseBody corpo = saida -> exportacao.gerar(filtro, contexto, saida);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(ExportacaoExcelService.CONTENT_TYPE_XLSX))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(nomeArquivo).build().toString())
                .header("X-Total-Registros", String.valueOf(total))
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(corpo);
    }

    @GetMapping("/resumo")
    public Map<String, Object> resumo(ContextoUsuario contexto) {
        return service.resumo(contexto.tenantId());
    }

    @GetMapping("/{id}")
    public NotaFiscal visualizar(ContextoUsuario contexto, @PathVariable Long id) {
        return service.buscarPorId(contexto.tenantId(), id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NotaFiscal salvar(ContextoUsuario contexto, @RequestBody NotaFiscal nota) {
        return service.salvar(contexto.tenantId(), nota);
    }

    @PutMapping("/{id}")
    public NotaFiscal atualizar(ContextoUsuario contexto, @PathVariable Long id, @RequestBody NotaFiscal nota) {
        return service.atualizar(contexto.tenantId(), id, nota);
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public NotaFiscal processarArquivo(ContextoUsuario contexto,
                                       @RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return service.processarArquivo(contexto.tenantId(), arquivo.getOriginalFilename(),
                arquivo.getContentType(), arquivo.getBytes());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(ContextoUsuario contexto, @PathVariable Long id) {
        service.excluir(contexto.tenantId(), id);
    }
}
