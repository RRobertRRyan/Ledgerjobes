package com.transjobes.leitor.dto;

import com.transjobes.leitor.model.StatusProcessamento;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * Filtros da exportação: os mesmos da tabela de notas.
 * Preenchido a partir da query string, ex.:
 * /api/notas/exportar?busca=alfa&status=APROVADA&dataInicio=2026-01-01&dataFim=2026-12-31&incluirItens=true
 */
public class FiltroExportacaoDTO {
    private static final int TAMANHO_MAXIMO_BUSCA = 100;

    private String busca;
    private StatusProcessamento status;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dataInicio;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dataFim;

    private boolean incluirItens;

    public FiltroExportacaoDTO() {
    }

    public FiltroExportacaoDTO(String busca, StatusProcessamento status, LocalDate dataInicio,
                               LocalDate dataFim, boolean incluirItens) {
        this.busca = busca;
        this.status = status;
        this.dataInicio = dataInicio;
        this.dataFim = dataFim;
        this.incluirItens = incluirItens;
    }

    /** Lança IllegalArgumentException (HTTP 400) se a combinação de filtros não fizer sentido. */
    public void validar() {
        if (busca != null && busca.length() > TAMANHO_MAXIMO_BUSCA) {
            throw new IllegalArgumentException("O termo de busca pode ter no máximo " + TAMANHO_MAXIMO_BUSCA + " caracteres.");
        }
        if (dataInicio != null && dataFim != null && dataInicio.isAfter(dataFim)) {
            throw new IllegalArgumentException("A data inicial não pode ser posterior à data final.");
        }
    }

    /** Busca sem espaços nas pontas, ou null quando vazia. */
    public String buscaNormalizada() {
        return busca == null || busca.isBlank() ? null : busca.trim();
    }

    public String getBusca() { return busca; }
    public void setBusca(String busca) { this.busca = busca; }
    public StatusProcessamento getStatus() { return status; }
    public void setStatus(StatusProcessamento status) { this.status = status; }
    public LocalDate getDataInicio() { return dataInicio; }
    public void setDataInicio(LocalDate dataInicio) { this.dataInicio = dataInicio; }
    public LocalDate getDataFim() { return dataFim; }
    public void setDataFim(LocalDate dataFim) { this.dataFim = dataFim; }
    public boolean isIncluirItens() { return incluirItens; }
    public void setIncluirItens(boolean incluirItens) { this.incluirItens = incluirItens; }
}
