package com.transjobes.leitor.exception;

import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.validation.BindException;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(NotaInvalidaException.class)
    public ResponseEntity<Map<String, String>> tratarNotaInvalida(NotaInvalidaException exception) {
        return ResponseEntity.badRequest().body(Map.of("erro", exception.getMessage()));
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> tratarArgumentoInvalido(IllegalArgumentException exception) {
        return ResponseEntity.badRequest().body(Map.of("erro", exception.getMessage()));
    }

    /** Filtro com valor inválido na URL (ex.: status=XYZ ou data fora do formato AAAA-MM-DD). */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class, BindException.class})
    public ResponseEntity<Map<String, String>> tratarFiltroInvalido(Exception exception) {
        return ResponseEntity.badRequest().body(Map.of("erro",
                "Filtro inválido. Verifique o status e as datas (formato AAAA-MM-DD)."));
    }

    /** Perfil sem permissão para a operação (ex.: relatório financeiro). */
    @ExceptionHandler(AcessoNegadoException.class)
    public ResponseEntity<Map<String, String>> tratarAcessoNegado(AcessoNegadoException exception) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("erro", exception.getMessage()));
    }

    /** Exportação acima do limite de linhas configurado. */
    @ExceptionHandler(LimiteExportacaoExcedidoException.class)
    public ResponseEntity<Map<String, String>> tratarLimiteExcedido(LimiteExportacaoExcedidoException exception) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).body(Map.of("erro", exception.getMessage()));
    }

    @ExceptionHandler({DataIntegrityViolationException.class})
    public ResponseEntity<Map<String, String>> tratarDuplicidade(DataIntegrityViolationException exception) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("erro", "Já existe uma nota cadastrada com esta chave de acesso."));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> tratarArquivoGrande(MaxUploadSizeExceededException exception) {
        return ResponseEntity.badRequest().body(Map.of("erro", "O arquivo excede o limite permitido de 15 MB."));
    }
}
