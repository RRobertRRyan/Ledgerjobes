package com.transjobes.leitor.service;

import com.transjobes.leitor.config.ContextoUsuario;
import com.transjobes.leitor.dto.FiltroExportacaoDTO;
import com.transjobes.leitor.exception.AcessoNegadoException;
import com.transjobes.leitor.exception.LimiteExportacaoExcedidoException;
import com.transjobes.leitor.exception.NotaInvalidaException;
import com.transjobes.leitor.model.ArquivoOriginal;
import com.transjobes.leitor.model.ItemNota;
import com.transjobes.leitor.model.NotaFiscal;
import com.transjobes.leitor.repository.NotaFiscalRepository;
import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gera o relatório de conferência .xlsx das notas fiscais.
 *
 * O Excel é apenas um relatório: a fonte de verdade continua sendo o arquivo original
 * (XML/PDF/imagem) na guarda imutável, referenciado aqui pelo SHA-256.
 * Usa SXSSFWorkbook (streaming): só uma janela de linhas fica em memória.
 */
@Service
public class ExportacaoExcelService {
    public static final String CONTENT_TYPE_XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private static final Logger auditoria = LoggerFactory.getLogger("AUDITORIA");
    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final int TAMANHO_LOTE = 500;
    private static final int LINHAS_EM_MEMORIA = 200;
    private static final String CARACTERES_DE_FORMULA = "=+-@\t\r";
    private static final String AVISO = "Este arquivo é um relatório de conferência e NÃO substitui o XML fiscal. "
            + "O documento original (XML, PDF ou imagem) permanece guardado de forma imutável e é identificado "
            + "pelo hash SHA-256 da aba Resumo_Notas.";

    private static final String[] COLUNAS_RESUMO = {"ID Nota", "Chave de Acesso", "CNPJ Emitente", "Razão Social",
            "Data Emissão", "Valor Total", "Status Processamento", "Evento Fiscal", "Job/OS", "Erros",
            "Tem XML Original", "Hash Original (SHA-256)"};
    private static final int[] LARGURAS_RESUMO = {10, 50, 18, 42, 14, 16, 22, 38, 14, 60, 17, 70};

    private static final String[] COLUNAS_ITENS = {"ID Nota", "Chave de Acesso", "Nº Item", "Descrição",
            "Quantidade", "Valor Unitário", "Valor Total Item"};
    private static final int[] LARGURAS_ITENS = {10, 50, 9, 50, 14, 16, 18};

    private final NotaFiscalRepository repository;
    private final GuardaArquivoOriginalService guarda;
    private final ValidadorFiscal validador;
    private final EntityManager entityManager;
    private final long limiteLinhas;
    private final Set<String> perfisPermitidos;

    public ExportacaoExcelService(NotaFiscalRepository repository, GuardaArquivoOriginalService guarda,
                                  ValidadorFiscal validador, EntityManager entityManager,
                                  @Value("${app.exportacao.limite-linhas}") long limiteLinhas,
                                  @Value("${app.exportacao.perfis-permitidos}") Set<String> perfisPermitidos) {
        this.repository = repository;
        this.guarda = guarda;
        this.validador = validador;
        this.entityManager = entityManager;
        this.limiteLinhas = limiteLinhas;
        this.perfisPermitidos = perfisPermitidos.stream()
                .map(p -> p.trim().toUpperCase(Locale.ROOT)).collect(Collectors.toUnmodifiableSet());
    }

    /**
     * Valida permissão, filtros e limite ANTES de começar a enviar o arquivo (depois que o
     * download começa não dá mais para responder 403/400/413). Devolve o total de notas.
     */
    @Transactional(readOnly = true)
    public long prepararExportacao(FiltroExportacaoDTO filtro, ContextoUsuario contexto) {
        if (!contexto.temPerfil(perfisPermitidos)) {
            registrarAuditoria("NEGADA_PERFIL", contexto, filtro, 0, 0, 0);
            throw new AcessoNegadoException("Seu perfil (" + contexto.perfil()
                    + ") não tem permissão para gerar relatórios financeiros.");
        }
        filtro.validar();
        long total = repository.contar(contexto.tenantId(), filtro.buscaNormalizada(), filtro.getStatus(),
                filtro.getDataInicio(), filtro.getDataFim());
        if (total == 0) {
            registrarAuditoria("SEM_RESULTADOS", contexto, filtro, 0, 0, 0);
        }
        if (total > limiteLinhas) {
            registrarAuditoria("NEGADA_LIMITE", contexto, filtro, total, 0, 0);
            throw new LimiteExportacaoExcedidoException("A exportação teria " + total
                    + " notas, acima do limite de " + limiteLinhas + ". Refine os filtros (ex.: período menor).");
        }
        return total;
    }

    /** Escreve o .xlsx na saída. Chame só depois de {@link #prepararExportacao}. */
    @Transactional(readOnly = true)
    public void gerar(FiltroExportacaoDTO filtro, ContextoUsuario contexto, OutputStream saida) throws IOException {
        long inicio = System.currentTimeMillis();
        LocalDateTime geradoEm = LocalDateTime.now(FUSO);
        long totalNotas = 0;
        long totalItens = 0;

        SXSSFWorkbook workbook = new SXSSFWorkbook(LINHAS_EM_MEMORIA);
        try {
            workbook.setCompressTempFiles(true);
            Estilos estilos = new Estilos(workbook);

            SXSSFSheet resumo = criarAba(workbook, "Resumo_Notas", COLUNAS_RESUMO, LARGURAS_RESUMO, estilos);
            SXSSFSheet itens = filtro.isIncluirItens()
                    ? criarAba(workbook, "Itens_Notas", COLUNAS_ITENS, LARGURAS_ITENS, estilos) : null;
            int linhaResumo = 1;
            int linhaItem = 1;

            int pagina = 0;
            Page<NotaFiscal> lote;
            do {
                lote = repository.pesquisar(contexto.tenantId(), filtro.buscaNormalizada(), filtro.getStatus(),
                        filtro.getDataInicio(), filtro.getDataFim(),
                        PageRequest.of(pagina++, TAMANHO_LOTE, Sort.by(Sort.Direction.ASC, "id")));
                Map<String, ArquivoOriginal> originais = guarda.buscarPorHashes(contexto.tenantId(),
                        lote.getContent().stream().map(NotaFiscal::getArquivoSha256)
                                .filter(Objects::nonNull).collect(Collectors.toSet()));

                for (NotaFiscal nota : lote) {
                    // Nota digitada sem arquivo: sem hash (Map.of().get(null) lançaria NPE).
                    ArquivoOriginal original = nota.getArquivoSha256() == null ? null : originais.get(nota.getArquivoSha256());
                    escreverResumo(resumo.createRow(linhaResumo++), nota, original, estilos);
                    totalNotas++;
                    if (itens != null) {
                        List<ItemNota> itensNota = nota.getItens();
                        for (int i = 0; i < itensNota.size(); i++) {
                            escreverItem(itens.createRow(linhaItem++), nota, i + 1, itensNota.get(i), estilos);
                            totalItens++;
                        }
                    }
                }
                // Libera as entidades do lote: mantém a memória estável em exportações grandes.
                entityManager.clear();
            } while (lote.hasNext());

            finalizarAba(resumo, linhaResumo, COLUNAS_RESUMO.length);
            if (itens != null) {
                finalizarAba(itens, linhaItem, COLUNAS_ITENS.length);
            }
            escreverAuditoria(workbook, estilos, filtro, contexto, geradoEm, totalNotas,
                    itens != null ? totalItens : null);

            workbook.write(saida);
        } finally {
            workbook.close(); // também apaga os arquivos temporários do streaming
        }
        registrarAuditoria("CONCLUIDA", contexto, filtro, totalNotas, totalItens, System.currentTimeMillis() - inicio);
    }

    // ---------------------------------------------------------------- abas

    private SXSSFSheet criarAba(SXSSFWorkbook workbook, String nome, String[] colunas, int[] larguras, Estilos estilos) {
        SXSSFSheet aba = workbook.createSheet(nome);
        Row cabecalho = aba.createRow(0);
        for (int i = 0; i < colunas.length; i++) {
            Cell celula = cabecalho.createCell(i);
            celula.setCellValue(colunas[i]);
            celula.setCellStyle(estilos.cabecalho);
            aba.setColumnWidth(i, larguras[i] * 256);
        }
        aba.createFreezePane(0, 1);
        return aba;
    }

    private void finalizarAba(SXSSFSheet aba, int proximaLinha, int colunas) {
        aba.setAutoFilter(new CellRangeAddress(0, Math.max(0, proximaLinha - 1), 0, colunas - 1));
    }

    private void escreverResumo(Row linha, NotaFiscal nota, ArquivoOriginal original, Estilos estilos) {
        numeroInteiro(linha, 0, nota.getId(), estilos);
        textoCodigo(linha, 1, nota.getChaveAcesso(), estilos);
        textoCodigo(linha, 2, nota.getCnpjEmitente(), estilos);
        texto(linha, 3, nota.getFornecedor(), estilos);
        data(linha, 4, nota.getDataEmissao(), estilos);
        moeda(linha, 5, nota.getValorTotal(), estilos);
        texto(linha, 6, nota.getStatus() == null ? null : nota.getStatus().getDescricao(), estilos);
        texto(linha, 7, nota.getEventoFiscal() == null ? "Não informado no arquivo" : nota.getEventoFiscal(), estilos);
        texto(linha, 8, nota.getJobOs(), estilos);
        texto(linha, 9, erros(nota, original), estilos);
        texto(linha, 10, original != null && original.getTipo() == ArquivoOriginal.Tipo.XML ? "Sim" : "Não", estilos);
        textoCodigo(linha, 11, nota.getArquivoSha256(), estilos);
    }

    private void escreverItem(Row linha, NotaFiscal nota, int numero, ItemNota item, Estilos estilos) {
        numeroInteiro(linha, 0, nota.getId(), estilos);
        textoCodigo(linha, 1, nota.getChaveAcesso(), estilos);
        numeroInteiro(linha, 2, (long) numero, estilos);
        texto(linha, 3, item.getDescricao(), estilos);
        decimal(linha, 4, item.getQuantidade(), estilos.quantidade);
        decimal(linha, 5, item.getValorUnitario(), estilos.valorUnitario);
        moeda(linha, 6, item.getValorTotal(), estilos);
    }

    private void escreverAuditoria(SXSSFWorkbook workbook, Estilos estilos, FiltroExportacaoDTO filtro,
                                   ContextoUsuario contexto, LocalDateTime geradoEm, long totalNotas, Long totalItens) {
        SXSSFSheet aba = workbook.createSheet("Auditoria_Exportacao");
        aba.setColumnWidth(0, 34 * 256);
        aba.setColumnWidth(1, 110 * 256);
        int n = 0;
        Row cabecalho = aba.createRow(n++);
        cabecalho.createCell(0).setCellValue("Campo");
        cabecalho.createCell(1).setCellValue("Valor");
        cabecalho.getCell(0).setCellStyle(estilos.cabecalho);
        cabecalho.getCell(1).setCellStyle(estilos.cabecalho);

        Row linha = aba.createRow(n++);
        texto(linha, 0, "Gerado em (horário de Brasília)", estilos);
        Cell celulaData = linha.createCell(1);
        celulaData.setCellValue(geradoEm);
        celulaData.setCellStyle(estilos.dataHora);

        n = parAuditoria(aba, n, "Empresa (tenant)", contexto.tenantId(), estilos);
        n = parAuditoria(aba, n, "Usuário", contexto.usuarioId(), estilos);
        n = parAuditoria(aba, n, "Perfil", contexto.perfil(), estilos);
        n = parAuditoria(aba, n, "Filtro: busca", valorOuTodos(filtro.buscaNormalizada()), estilos);
        n = parAuditoria(aba, n, "Filtro: status",
                filtro.getStatus() == null ? "(todos)" : filtro.getStatus().getDescricao(), estilos);
        n = parAuditoria(aba, n, "Filtro: data de emissão inicial", valorOuTodos(filtro.getDataInicio()), estilos);
        n = parAuditoria(aba, n, "Filtro: data de emissão final", valorOuTodos(filtro.getDataFim()), estilos);
        n = parAuditoria(aba, n, "Aba de itens incluída", filtro.isIncluirItens() ? "Sim" : "Não", estilos);

        Row linhaTotal = aba.createRow(n++);
        texto(linhaTotal, 0, "Total de notas exportadas", estilos);
        numeroInteiro(linhaTotal, 1, totalNotas, estilos);
        if (totalItens != null) {
            Row linhaItens = aba.createRow(n++);
            texto(linhaItens, 0, "Total de itens exportados", estilos);
            numeroInteiro(linhaItens, 1, totalItens, estilos);
        }
        Row linhaLimite = aba.createRow(n++);
        texto(linhaLimite, 0, "Limite de notas por exportação", estilos);
        numeroInteiro(linhaLimite, 1, limiteLinhas, estilos);

        Row linhaAviso = aba.createRow(n + 1);
        texto(linhaAviso, 0, "AVISO", estilos);
        Cell aviso = linhaAviso.createCell(1);
        aviso.setCellValue(AVISO);
        aviso.setCellStyle(estilos.aviso);
        linhaAviso.setHeightInPoints(48);
    }

    private int parAuditoria(SXSSFSheet aba, int numeroLinha, String campo, String valor, Estilos estilos) {
        Row linha = aba.createRow(numeroLinha);
        texto(linha, 0, campo, estilos);
        texto(linha, 1, valor, estilos);
        return numeroLinha + 1;
    }

    private String valorOuTodos(Object valor) {
        return valor == null ? "(todos)" : valor.toString();
    }

    /** Problemas atuais da nota, revalidados no momento da exportação. */
    private String erros(NotaFiscal nota, ArquivoOriginal original) {
        StringBuilder erros = new StringBuilder();
        try {
            validador.validar(nota);
        } catch (NotaInvalidaException exception) {
            erros.append(exception.getMessage());
        }
        if (nota.getArquivoSha256() == null) {
            anexar(erros, "Sem arquivo original vinculado (cadastro manual ou nota anterior à guarda).");
        } else if (original == null) {
            anexar(erros, "Arquivo original não localizado na guarda.");
        }
        return erros.toString();
    }

    private void anexar(StringBuilder destino, String mensagem) {
        if (!destino.isEmpty()) {
            destino.append(" | ");
        }
        destino.append(mensagem);
    }

    // ---------------------------------------------------------------- células tipadas

    /** Texto livre (fornecedor, OCR, itens...): sempre sanitizado contra fórmulas. */
    private void texto(Row linha, int coluna, String valor, Estilos estilos) {
        Cell celula = linha.createCell(coluna);
        celula.setCellValue(sanitizar(valor));
        celula.setCellStyle(estilos.texto);
    }

    /** Códigos (chave, CNPJ, hash): texto puro, sem notação científica e com zeros à esquerda. */
    private void textoCodigo(Row linha, int coluna, String valor, Estilos estilos) {
        Cell celula = linha.createCell(coluna);
        celula.setCellValue(sanitizar(valor));
        celula.setCellStyle(estilos.codigo);
    }

    private void numeroInteiro(Row linha, int coluna, Long valor, Estilos estilos) {
        Cell celula = linha.createCell(coluna);
        if (valor != null) {
            celula.setCellValue(valor);
        }
        celula.setCellStyle(estilos.inteiro);
    }

    private void moeda(Row linha, int coluna, BigDecimal valor, Estilos estilos) {
        decimal(linha, coluna, valor, estilos.moeda);
    }

    private void decimal(Row linha, int coluna, BigDecimal valor, CellStyle estilo) {
        Cell celula = linha.createCell(coluna);
        if (valor != null) {
            // Célula numérica (o Excel guarda double); o formato cuida das casas decimais.
            celula.setCellValue(valor.doubleValue());
        }
        celula.setCellStyle(estilo);
    }

    private void data(Row linha, int coluna, LocalDate valor, Estilos estilos) {
        Cell celula = linha.createCell(coluna);
        if (valor != null) {
            celula.setCellValue(valor);
        }
        celula.setCellStyle(estilos.data);
    }

    /**
     * Evita "formula injection" (CSV/Excel injection): textos que começam com = + - @ TAB ou CR
     * recebem um apóstrofo na frente, para nunca serem interpretados como fórmula.
     */
    static String sanitizar(String valor) {
        if (valor == null || valor.isEmpty()) {
            return "";
        }
        return CARACTERES_DE_FORMULA.indexOf(valor.charAt(0)) >= 0 ? "'" + valor : valor;
    }

    // ---------------------------------------------------------------- auditoria (log)

    private void registrarAuditoria(String resultado, ContextoUsuario contexto, FiltroExportacaoDTO filtro,
                                    long notas, long itens, long duracaoMs) {
        auditoria.info("evento=EXPORTACAO_XLSX resultado={} tenant_id={} usuario_id={} perfil={} "
                        + "filtros=[busca={}, status={}, dataInicio={}, dataFim={}, incluirItens={}] "
                        + "notas={} itens={} duracao_ms={} timestamp={}",
                resultado, contexto.tenantId(), contexto.usuarioId(), contexto.perfil(),
                mascarar(filtro.buscaNormalizada()), filtro.getStatus(), filtro.getDataInicio(),
                filtro.getDataFim(), filtro.isIncluirItens(), notas, itens, duracaoMs,
                java.time.OffsetDateTime.now(FUSO));
    }

    /** LGPD: no log, sequências longas de dígitos da busca (CPF, CNPJ, chave) ficam mascaradas. */
    static String mascarar(String busca) {
        if (busca == null) {
            return null;
        }
        String semQuebras = busca.replaceAll("[\\r\\n\\t]", " ");
        return semQuebras.replaceAll("(\\d{3})\\d{3,}(\\d{2})", "$1***$2");
    }

    // ---------------------------------------------------------------- estilos

    private static final class Estilos {
        final CellStyle cabecalho;
        final CellStyle texto;
        final CellStyle codigo;
        final CellStyle inteiro;
        final CellStyle moeda;
        final CellStyle valorUnitario;
        final CellStyle quantidade;
        final CellStyle data;
        final CellStyle dataHora;
        final CellStyle aviso;

        Estilos(SXSSFWorkbook workbook) {
            var formato = workbook.createDataFormat();

            XSSFFont fonteCabecalho = (XSSFFont) workbook.createFont();
            fonteCabecalho.setBold(true);
            fonteCabecalho.setColor(IndexedColors.WHITE.getIndex());
            XSSFCellStyle estiloCabecalho = (XSSFCellStyle) workbook.createCellStyle();
            estiloCabecalho.setFont(fonteCabecalho);
            // Verde Transjobes (#1D6B3B), o mesmo da sidebar do sistema.
            estiloCabecalho.setFillForegroundColor(new XSSFColor(new byte[] {(byte) 0x1D, (byte) 0x6B, (byte) 0x3B}, null));
            estiloCabecalho.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            estiloCabecalho.setBorderBottom(BorderStyle.THIN);
            cabecalho = estiloCabecalho;

            texto = workbook.createCellStyle();
            texto.setDataFormat(formato.getFormat("@"));

            codigo = workbook.createCellStyle();
            codigo.setDataFormat(formato.getFormat("@"));

            inteiro = workbook.createCellStyle();
            inteiro.setDataFormat(formato.getFormat("0"));

            moeda = workbook.createCellStyle();
            moeda.setDataFormat(formato.getFormat("#,##0.00"));

            // Valor unitário da NF-e pode ter mais de 2 casas (ex.: combustível 6,189).
            valorUnitario = workbook.createCellStyle();
            valorUnitario.setDataFormat(formato.getFormat("#,##0.00##"));

            quantidade = workbook.createCellStyle();
            quantidade.setDataFormat(formato.getFormat("#,##0.0000"));

            data = workbook.createCellStyle();
            data.setDataFormat(formato.getFormat("yyyy-mm-dd"));

            dataHora = workbook.createCellStyle();
            dataHora.setDataFormat(formato.getFormat("yyyy-mm-dd hh:mm:ss"));

            XSSFFont fonteAviso = (XSSFFont) workbook.createFont();
            fonteAviso.setBold(true);
            aviso = workbook.createCellStyle();
            aviso.setFont(fonteAviso);
            aviso.setWrapText(true);
            aviso.setDataFormat(formato.getFormat("@"));
        }
    }
}
