package com.transjobes.leitor.exception;

import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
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
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /** Nota inexistente ou de outro tenant: 404 (mesma resposta nos dois casos). */
    @ExceptionHandler(NotaNaoEncontradaException.class)
    public ResponseEntity<Map<String, String>> tratarNaoEncontrada(NotaNaoEncontradaException exception) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("erro", exception.getMessage()));
    }

    /** JSON malformado ou com tipos errados: não repassa o detalhe do Jackson. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> tratarJsonInvalido(HttpMessageNotReadableException exception) {
        return ResponseEntity.badRequest().body(Map.of("erro", "Corpo da requisição inválido."));
    }

    /**
     * Rede de segurança: qualquer erro não previsto vira 500 com mensagem neutra e um código de
     * rastreio; stack trace, SQL e nomes de classe ficam só no log do servidor.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> tratarErroInesperado(Exception exception) {
        if (exception instanceof ErrorResponse resposta) { // 404/405/415 do próprio Spring
            return ResponseEntity.status(resposta.getStatusCode()).body(Map.of("erro", "Requisição não suportada."));
        }
        String rastreio = UUID.randomUUID().toString().substring(0, 8);
        log.error("Erro inesperado [{}]", rastreio, exception);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(Map.of("erro", "Erro interno. Código de rastreio: " + rastreio));
    }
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
                .body(Map.of("erro", "Não foi possível gravar: registro duplicado ou dado fora do formato permitido."));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, String>> tratarArquivoGrande(MaxUploadSizeExceededException exception) {
        return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE)
                .body(Map.of("erro", "O arquivo excede o limite permitido de 15 MB."));
    }
}
