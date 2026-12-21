package com.transjobes.leitor.service;

import com.transjobes.leitor.exception.NotaInvalidaException;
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
    private final NotaFiscalRepository repository;
    private final ValidadorFiscal validador;

    public NotaFiscalServiceImpl(NotaFiscalRepository repository, ValidadorFiscal validador) {
        this.repository = repository;
        this.validador = validador;
    }

    @Override
    @Transactional
    public NotaFiscal salvar(NotaFiscal nota) {
        validarChaveDuplicada(nota.getChaveAcesso(), null);
        validador.validar(nota);
        nota.setStatus(StatusProcessamento.APROVADA);
        return repository.save(nota);
    }

    @Override
    @Transactional
    public NotaFiscal atualizar(Long id, NotaFiscal nota) {
        NotaFiscal existente = buscarPorId(id);
        validarChaveDuplicada(nota.getChaveAcesso(), id);
        validador.validar(nota);
        existente.setChaveAcesso(nota.getChaveAcesso());
        existente.setCnpjEmitente(nota.getCnpjEmitente());
        existente.setFornecedor(nota.getFornecedor());
        existente.setValorTotal(nota.getValorTotal());
        existente.setDataEmissao(nota.getDataEmissao());
        existente.setArquivoNome(nota.getArquivoNome());
        existente.setItens(nota.getItens());
        existente.setStatus(StatusProcessamento.APROVADA);
        return repository.save(existente);
    }

    @Override
    @Transactional(readOnly = true)
    public NotaFiscal buscarPorId(Long id) {
        NotaFiscal nota = repository.findById(id)
                .orElseThrow(() -> new NotaInvalidaException("Nota fiscal não encontrada: " + id));
        // Carrega os itens (LAZY) dentro da transação: open-in-view está desligado.
        Hibernate.initialize(nota.getItens());
        return nota;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<NotaFiscal> pesquisar(String termo, StatusProcessamento status, int pagina, int tamanho) {
        if (pagina < 0 || tamanho < 1 || tamanho > 100) {
            throw new IllegalArgumentException("A página deve ser não negativa e o tamanho deve estar entre 1 e 100.");
        }
        String termoNormalizado = termo == null || termo.isBlank() ? null : termo.trim();
        Page<NotaFiscal> resultado = repository.pesquisar(termoNormalizado, status,
                PageRequest.of(pagina, tamanho, Sort.by(Sort.Direction.DESC, "id")));
        resultado.forEach(nota -> Hibernate.initialize(nota.getItens()));
        return resultado;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> resumo() {
        long total = repository.count();
        long processadas = repository.countByStatus(StatusProcessamento.APROVADA);
        long revisao = repository.countByStatus(StatusProcessamento.REVISAO_HUMANA);
        return Map.of("totalNotas", total, "processadas", processadas,
                "emRevisao", revisao, "valorTotal", repository.somarValoresTotais());
    }

    @Override
    @Transactional
    public void excluir(Long id) {
        if (!repository.existsById(id)) {
            throw new NotaInvalidaException("Nota fiscal não encontrada: " + id);
        }
        repository.deleteById(id);
    }

    @Override
    public NotaFiscal processarArquivo(String nomeArquivo, String contentType, byte[] conteudo) {
        if (conteudo == null || conteudo.length == 0) {
            throw new NotaInvalidaException("O arquivo enviado está vazio.");
        }
        String nome = nomeArquivo == null ? "arquivo" : nomeArquivo;
        String extensao = nome.toLowerCase(Locale.ROOT);
        if (extensao.endsWith(".xml") || (contentType != null && contentType.contains("xml"))) {
            return classificar(lerXmlNfe(nome, conteudo));
        }
        if (extensao.endsWith(".pdf") || extensao.matches(".*\\.(png|jpe?g|webp|tiff?)$")) {
            return classificar(lerDocumentoDigitalizado(nome, conteudo));
        }
        throw new NotaInvalidaException("Formato não suportado. Envie um XML, PDF ou imagem.");
    }

    /**
     * Define o status da nota lida (ainda não salva): DUPLICADA se a chave já existe,
     * PENDENTE se passou em todas as validações fiscais, REVISAO_HUMANA caso contrário.
     */
    private NotaFiscal classificar(NotaFiscal nota) {
        String chave = nota.getChaveAcesso();
        if (chave != null && repository.findByChaveAcesso(chave).isPresent()) {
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

    private NotaFiscal lerXmlNfe(String nomeArquivo, byte[] conteudo) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
            factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
            Element raiz = factory.newDocumentBuilder()
                    .parse(new ByteArrayInputStream(conteudo)).getDocumentElement();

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
        } catch (Exception exception) {
            throw new NotaInvalidaException("Não foi possível ler o XML da nota fiscal: "
                    + exception.getMessage());
        }
    }

    private void validarChaveDuplicada(String chave, Long idIgnorado) {
        if (chave != null) {
            repository.findByChaveAcesso(chave).ifPresent(nota -> {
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
