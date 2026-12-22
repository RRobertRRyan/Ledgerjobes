package com.transjobes.leitor.service;

import com.transjobes.leitor.exception.NotaInvalidaException;
import com.transjobes.leitor.exception.NotaNaoEncontradaException;
import com.transjobes.leitor.model.ArquivoOriginal;
import com.transjobes.leitor.model.ItemNota;
import com.transjobes.leitor.model.NotaFiscal;
import com.transjobes.leitor.model.StatusProcessamento;
import com.transjobes.leitor.repository.NotaFiscalRepository;
import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.hibernate.Hibernate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

@Service
public class NotaFiscalServiceImpl implements NotaFiscalService {
    private static final Logger log = LoggerFactory.getLogger(NotaFiscalServiceImpl.class);
    private static final int TAMANHO_MAXIMO_JOB_OS = 40;
    private static final int TAMANHO_MAXIMO_NOME_ARQUIVO = 200;

    private final NotaFiscalRepository repository;
    private final ValidadorFiscal validador;
    private final GuardaArquivoOriginalService guarda;

    public NotaFiscalServiceImpl(NotaFiscalRepository repository, ValidadorFiscal validador,
                                 GuardaArquivoOriginalService guarda) {
        this.repository = repository;
        this.validador = validador;
        this.guarda = guarda;
    }

    @Override
    @Transactional
    public NotaFiscal salvar(String tenantId, NotaFiscal nota) {
        validarChaveDuplicada(tenantId, nota.getChaveAcesso(), null);
        validador.validar(nota);
        vincularArquivoOriginal(tenantId, nota);
        nota.setId(null);
        nota.setTenantId(tenantId);
        nota.setJobOs(normalizarJobOs(nota.getJobOs()));
        nota.setStatus(StatusProcessamento.APROVADA);
        return repository.save(nota);
    }

    @Override
    @Transactional
    public NotaFiscal atualizar(String tenantId, Long id, NotaFiscal nota) {
        NotaFiscal existente = buscarPorId(tenantId, id);
        validarChaveDuplicada(tenantId, nota.getChaveAcesso(), id);
        validador.validar(nota);
        existente.setChaveAcesso(nota.getChaveAcesso());
        existente.setCnpjEmitente(nota.getCnpjEmitente());
        existente.setFornecedor(nota.getFornecedor());
        existente.setValorTotal(nota.getValorTotal());
        existente.setDataEmissao(nota.getDataEmissao());
        existente.setJobOs(normalizarJobOs(nota.getJobOs()));
        existente.setItens(nota.getItens());
        existente.setStatus(StatusProcessamento.APROVADA);
        // arquivoNome, arquivoSha256 e eventoFiscal vêm do arquivo original e não mudam na edição.
        return repository.save(existente);
    }

    /**
     * Nome do arquivo e evento fiscal (protocolo SEFAZ) vêm sempre da guarda, nunca do corpo da
     * requisição: assim o relatório não exibe "Autorizado" nem "Tem XML" forjados pelo cliente.
     */
    private void vincularArquivoOriginal(String tenantId, NotaFiscal nota) {
        nota.setArquivoNome(null);
        nota.setEventoFiscal(null);
        if (nota.getArquivoSha256() == null) {
            return;
        }
        ArquivoOriginal original = guarda.buscar(tenantId, nota.getArquivoSha256())
                .orElseThrow(() -> new NotaInvalidaException("O arquivo original informado não está na guarda desta empresa."));
        if (repository.existsByTenantIdAndArquivoSha256(tenantId, original.getSha256())) {
            throw new NotaInvalidaException("Este arquivo original já está vinculado a outra nota.");
        }
        nota.setArquivoNome(original.getNomeOriginal());
        if (original.getTipo() == ArquivoOriginal.Tipo.XML) {
            nota.setEventoFiscal(lerProtocolo(lerXmlSeguro(guarda.ler(original))));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public NotaFiscal buscarPorId(String tenantId, Long id) {
        NotaFiscal nota = repository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new NotaNaoEncontradaException(id));
        // Carrega os itens (LAZY) dentro da transação: open-in-view está desligado.
        Hibernate.initialize(nota.getItens());
        return nota;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<NotaFiscal> pesquisar(String tenantId, String termo, StatusProcessamento status,
                                      LocalDate dataInicio, LocalDate dataFim, int pagina, int tamanho) {
        if (pagina < 0 || tamanho < 1 || tamanho > 100) {
            throw new IllegalArgumentException("A página deve ser não negativa e o tamanho deve estar entre 1 e 100.");
        }
        if (dataInicio != null && dataFim != null && dataInicio.isAfter(dataFim)) {
            throw new IllegalArgumentException("A data inicial não pode ser posterior à data final.");
        }
        String termoNormalizado = termo == null || termo.isBlank() ? null : termo.trim();
        Page<NotaFiscal> resultado = repository.pesquisar(tenantId, termoNormalizado, status, dataInicio, dataFim,
                PageRequest.of(pagina, tamanho, Sort.by(Sort.Direction.DESC, "id")));
        resultado.forEach(nota -> Hibernate.initialize(nota.getItens()));
        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> resumo(String tenantId) {
        long total = repository.countByTenantId(tenantId);
        long processadas = repository.countByTenantIdAndStatus(tenantId, StatusProcessamento.APROVADA);
        long revisao = repository.countByTenantIdAndStatus(tenantId, StatusProcessamento.REVISAO_HUMANA);
        return Map.of("totalNotas", total, "processadas", processadas,
                "emRevisao", revisao, "valorTotal", repository.somarValoresTotais(tenantId));
    }

    @Override
    @Transactional
    public void excluir(String tenantId, Long id) {
        if (!repository.existsByIdAndTenantId(id, tenantId)) {
            throw new NotaNaoEncontradaException(id);
        }
        // Exclui só o registro da nota: o arquivo original continua na guarda imutável.
        repository.deleteById(id);
    }

    @Override
    public NotaFiscal processarArquivo(String tenantId, String nomeArquivo, String contentType, byte[] conteudo) {
        if (conteudo == null || conteudo.length == 0) {
            throw new NotaInvalidaException("O arquivo enviado está vazio.");
        }
        String nome = sanitizarNomeArquivo(nomeArquivo);
        String extensao = nome.toLowerCase(Locale.ROOT);
        boolean declaradoXml = extensao.endsWith(".xml") || (contentType != null && contentType.contains("xml"));
        // O tipo real vem dos primeiros bytes (assinatura), não da extensão nem do Content-Type do cliente.
        String tipoReal = AssinaturaArquivo.detectar(conteudo);
        NotaFiscal nota;
        if (declaradoXml && "application/xml".equals(tipoReal)) {
            nota = lerXmlNfe(nome, conteudo);
        } else if (extensao.endsWith(".pdf") && "application/pdf".equals(tipoReal)) {
            nota = lerDocumentoDigitalizado(nome, conteudo);
        } else if (extensao.matches(".*\\.(png|jpe?g|webp|tiff?)$") && tipoReal != null && tipoReal.startsWith("image/")) {
            nota = lerDocumentoDigitalizado(nome, conteudo);
        } else {
            throw new NotaInvalidaException("Formato não suportado ou conteúdo diferente da extensão. Envie um XML, PDF ou imagem.");
        }
        nota.setArquivoNome(nome);
        // Só guarda depois de confirmar que o formato é aceito e o conteúdo pôde ser lido.
        nota.setArquivoSha256(guarda.guardar(tenantId, nome, tipoReal, conteudo).getSha256());
        return classificar(tenantId, nota);
    }

    /**
     * Define o status da nota lida (ainda não salva): DUPLICADA se a chave já existe,
     * PENDENTE se passou em todas as validações fiscais, REVISAO_HUMANA caso contrário.
     */
    private NotaFiscal classificar(String tenantId, NotaFiscal nota) {
        String chave = nota.getChaveAcesso();
        if (chave != null && repository.findByTenantIdAndChaveAcesso(tenantId, chave).isPresent()) {
            nota.setStatus(StatusProcessamento.DUPLICADA);
            nota.addAlerta("Já existe uma nota cadastrada com esta chave de acesso.");
            return nota;
        }
        try {
            validador.validar(nota);
            nota.setStatus(StatusProcessamento.PENDENTE);
        } catch (NotaInvalidaException exception) {
            nota.setStatus(StatusProcessamento.REVISAO_HUMANA);
            if (chave != null || nota.getAlertas().isEmpty()) {
                nota.addAlerta(exception.getMessage());
            }
        }
        return nota;
    }

    /**
     * OCR simulado: procura a chave de acesso (44 dígitos, com ou sem espaços) no texto bruto
     * do arquivo. Da chave derivam-se o CNPJ do emitente (posições 7-20) e o mês/ano de emissão.
     * Os demais campos ficam para conferência manual.
     */
    private NotaFiscal lerDocumentoDigitalizado(String nomeArquivo, byte[] conteudo) {
        NotaFiscal nota = new NotaFiscal();
        nota.setArquivoNome(nomeArquivo);
        String texto = new String(conteudo, StandardCharsets.ISO_8859_1);
        Matcher matcher = Pattern.compile("(?<!\\d)(\\d{4}(?:[ .]?\\d{4}){10})(?!\\d)").matcher(texto);
        while (matcher.find()) {
            String candidata = matcher.group(1).replaceAll("\\D", "");
            if (validador.chaveAcessoValida(candidata)) {
                nota.setChaveAcesso(candidata);
                nota.setCnpjEmitente(candidata.substring(6, 20));
                int ano = 2000 + Integer.parseInt(candidata.substring(2, 4));
                int mes = Integer.parseInt(candidata.substring(4, 6));
                if (mes >= 1 && mes <= 12) {
                    nota.setDataEmissao(LocalDate.of(ano, mes, 1));
                    nota.addAlerta("Data de emissão estimada pelo mês/ano da chave: confirme o dia.");
                }
                break;
            }
        }
        if (nota.getChaveAcesso() == null) {
            nota.addAlerta("Leitura automática não encontrou a chave de acesso: preencha os dados manualmente.");
        }
        return nota;
    }

    /** Só o nome-base (sem pastas), sem caracteres de controle e com tamanho limitado. */
    static String sanitizarNomeArquivo(String nomeArquivo) {
        if (nomeArquivo == null) {
            return "arquivo";
        }
        String nome = nomeArquivo.substring(Math.max(nomeArquivo.lastIndexOf('/'), nomeArquivo.lastIndexOf('\\')) + 1)
                .replaceAll("[\\p{Cntrl}]", "").trim();
        if (nome.isEmpty() || nome.equals(".") || nome.equals("..")) {
            return "arquivo";
        }
        if (nome.length() > TAMANHO_MAXIMO_NOME_ARQUIVO) {
            int ponto = nome.lastIndexOf('.');
            String ext = ponto > 0 && nome.length() - ponto <= 6 ? nome.substring(ponto) : "";
            nome = nome.substring(0, TAMANHO_MAXIMO_NOME_ARQUIVO - ext.length()) + ext;
        }
        return nome;
    }

    /** Parser com DOCTYPE proibido: bloqueia XXE e Billion Laughs. */
    private Element lerXmlSeguro(byte[] conteudo) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(conteudo)).getDocumentElement();
        } catch (Exception exception) {
            // O detalhe do parser fica só no log: o cliente recebe uma mensagem neutra.
            log.info("XML recusado: {}", exception.getMessage());
            throw new NotaInvalidaException("Não foi possível ler o XML da nota fiscal: arquivo malformado ou com DOCTYPE/entidades não permitidos.");
        }
    }

    private NotaFiscal lerXmlNfe(String nomeArquivo, byte[] conteudo) {
        Element raiz = lerXmlSeguro(conteudo);
        try {
            Element infNfe = primeiroElemento(raiz, "infNFe");
            if (infNfe == null) {
                throw new NotaInvalidaException("O XML não contém os dados de uma NF-e (infNFe).");
            }
            NotaFiscal nota = new NotaFiscal();
            nota.setArquivoNome(nomeArquivo);
            String id = infNfe.getAttribute("Id");
            if (id.startsWith("NFe")) {
                id = id.substring(3);
            }
            nota.setChaveAcesso(id.isBlank() ? texto(infNfe, "chNFe") : id);

            Element emit = primeiroElemento(infNfe, "emit");
            Element ide = primeiroElemento(infNfe, "ide");
            Element total = primeiroElemento(infNfe, "ICMSTot");
            if (emit != null) {
                nota.setCnpjEmitente(texto(emit, "CNPJ"));
                nota.setFornecedor(texto(emit, "xNome"));
            }
            if (ide != null) {
                String emissao = texto(ide, "dhEmi");
                if (emissao.isBlank()) {
                    emissao = texto(ide, "dEmi");
                }
                nota.setDataEmissao(parseData(emissao));
            }
            if (total != null) {
                nota.setValorTotal(decimal(texto(total, "vNF")));
            }
            nota.setEventoFiscal(lerProtocolo(raiz));

            NodeList detalhes = infNfe.getElementsByTagNameNS("*", "det");
            for (int i = 0; i < detalhes.getLength(); i++) {
                Node node = detalhes.item(i);
                if (!(node instanceof Element detalhe)) {
                    continue;
                }
                Element produto = primeiroElemento(detalhe, "prod");
                if (produto == null) {
                    continue;
                }
                BigDecimal quantidade = decimal(texto(produto, "qCom"));
                BigDecimal unitario = decimal(texto(produto, "vUnCom"));
                BigDecimal valor = decimal(texto(produto, "vProd"));
                nota.addItem(new ItemNota(texto(produto, "xProd"), quantidade, unitario, valor));
            }
            return nota;
        } catch (NotaInvalidaException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            log.info("XML de NF-e com estrutura inesperada: {}", exception.toString());
            throw new NotaInvalidaException("Não foi possível ler os dados da NF-e no XML.");
        }
    }

    /** Situação na SEFAZ a partir do protocolo de autorização (protNFe/infProt), se o XML o tiver. */
    private String lerProtocolo(Element raiz) {
        Element infProt = primeiroElemento(raiz, "infProt");
        if (infProt == null) {
            return null;
        }
        String codigo = texto(infProt, "cStat");
        String motivo = texto(infProt, "xMotivo");
        String descricao = (codigo + " - " + motivo).replaceAll("^ - | - $", "").trim();
        return descricao.isEmpty() ? null : descricao.substring(0, Math.min(descricao.length(), 160));
    }

    private String normalizarJobOs(String jobOs) {
        if (jobOs == null || jobOs.isBlank()) {
            return null;
        }
        String valor = jobOs.trim();
        if (valor.length() > TAMANHO_MAXIMO_JOB_OS) {
            throw new NotaInvalidaException("O Job/OS pode ter no máximo " + TAMANHO_MAXIMO_JOB_OS + " caracteres.");
        }
        return valor;
    }

    private void validarChaveDuplicada(String tenantId, String chave, Long idIgnorado) {
        if (chave != null) {
            repository.findByTenantIdAndChaveAcesso(tenantId, chave).ifPresent(nota -> {
                if (!nota.getId().equals(idIgnorado)) {
                    throw new NotaInvalidaException("Já existe uma nota cadastrada com esta chave de acesso.");
                }
            });
        }
    }

    private Element primeiroElemento(Element pai, String nome) {
        NodeList encontrados = pai.getElementsByTagNameNS("*", nome);
        return encontrados.getLength() == 0 ? null : (Element) encontrados.item(0);
    }

    private String texto(Element pai, String nome) {
        Element elemento = primeiroElemento(pai, nome);
        return elemento == null ? "" : elemento.getTextContent().trim();
    }

    private BigDecimal decimal(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(valor.trim());
        } catch (NumberFormatException exception) {
            throw new NotaInvalidaException("O XML contém um valor monetário ou quantidade inválida.");
        }
    }

    private LocalDate parseData(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return valor.length() > 10 ? OffsetDateTime.parse(valor).toLocalDate() : LocalDate.parse(valor);
        } catch (DateTimeParseException exception) {
            throw new NotaInvalidaException("O XML contém uma data de emissão inválida.");
        }
    }
}
