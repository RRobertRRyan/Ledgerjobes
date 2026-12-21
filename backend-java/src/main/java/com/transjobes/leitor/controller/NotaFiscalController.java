package com.transjobes.leitor.controller;

import com.transjobes.leitor.model.NotaFiscal;
import com.transjobes.leitor.model.StatusProcessamento;
import com.transjobes.leitor.service.NotaFiscalService;
import java.io.IOException;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/notas")
public class NotaFiscalController {
    private final NotaFiscalService service;

    public NotaFiscalController(NotaFiscalService service) {
        this.service = service;
    }

    @GetMapping
    public Page<NotaFiscal> listar(@RequestParam(defaultValue = "") String termo,
                                   @RequestParam(required = false) StatusProcessamento status,
                                   @RequestParam(defaultValue = "0") int pagina,
                                   @RequestParam(defaultValue = "10") int tamanho) {
        return service.pesquisar(termo, status, pagina, tamanho);
    }

    @GetMapping("/pesquisa")
    public Page<NotaFiscal> pesquisar(@RequestParam(defaultValue = "") String termo,
                                      @RequestParam(required = false) StatusProcessamento status,
                                      @RequestParam(defaultValue = "0") int pagina,
                                      @RequestParam(defaultValue = "10") int tamanho) {
        return service.pesquisar(termo, status, pagina, tamanho);
    }

    @GetMapping("/resumo")
    public Map<String, Object> resumo() {
        return service.resumo();
    }

    @GetMapping("/{id}")
    public NotaFiscal visualizar(@PathVariable Long id) {
        return service.buscarPorId(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public NotaFiscal salvar(@RequestBody NotaFiscal nota) {
        return service.salvar(nota);
    }

    @PutMapping("/{id}")
    public NotaFiscal atualizar(@PathVariable Long id, @RequestBody NotaFiscal nota) {
        return service.atualizar(id, nota);
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public NotaFiscal processarArquivo(@RequestParam("arquivo") MultipartFile arquivo) throws IOException {
        return service.processarArquivo(arquivo.getOriginalFilename(), arquivo.getContentType(),
                arquivo.getBytes());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) {
        service.excluir(id);
    }
}
