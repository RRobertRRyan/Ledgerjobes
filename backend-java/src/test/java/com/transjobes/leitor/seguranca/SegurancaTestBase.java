package com.transjobes.leitor.seguranca;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ThreadLocalRandom;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/**
 * Base dos testes de segurança: banco H2 em memória e guarda em pasta temporária,
 * isolados dos dados reais. Cada teste usa chaves de acesso aleatórias (Módulo 11 válido).
 */
@SpringBootTest
@AutoConfigureMockMvc
abstract class SegurancaTestBase {
    static final String TENANT_A = "empresa-a";
    static final String TENANT_B = "empresa-b";

    /** Uma pasta só para a JVM de testes: o contexto Spring é reaproveitado entre as classes. */
    static final Path guarda = criarPastaTemporaria();

    private static Path criarPastaTemporaria() {
        try {
            Path pasta = Files.createTempDirectory("guarda-teste-");
            pasta.toFile().deleteOnExit();
            return pasta;
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }

    @DynamicPropertySource
    static void propriedades(DynamicPropertyRegistry registro) {
        registro.add("spring.datasource.url", () -> "jdbc:h2:mem:seguranca;DB_CLOSE_DELAY=-1");
        registro.add("app.guarda.diretorio", () -> guarda.toString());
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    /** Requisição com o contexto (tenant/perfil) informado. */
    static <T extends MockHttpServletRequestBuilder> T como(T requisicao, String tenant, String perfil) {
        requisicao.header("X-Tenant-Id", tenant).header("X-Usuario-Id", "teste." + tenant).header("X-Perfil", perfil);
        return requisicao;
    }

    static MockMultipartHttpServletRequestBuilder upload(String tenant, String nome, String contentType, byte[] conteudo) {
        return como(multipart("/api/notas/upload")
                .file(new MockMultipartFile("arquivo", nome, contentType, conteudo)), tenant, "FINANCEIRO");
    }

    /** Chave de acesso de 44 dígitos com dígito verificador Módulo 11 correto. */
    static String chaveValida() {
        String base = "352412" + "12345678000199" + "55001" + String.format("%018d",
                ThreadLocalRandom.current().nextLong(1, 999_999_999_999_999_999L)).substring(0, 18);
        int soma = 0;
        int peso = 2;
        for (int i = base.length() - 1; i >= 0; i--) {
            soma += (base.charAt(i) - '0') * peso;
            peso = peso == 9 ? 2 : peso + 1;
        }
        int resto = soma % 11;
        return base + (resto < 2 ? 0 : 11 - resto);
    }

    static byte[] xmlNfe(String chave, boolean comProtocolo) {
        String protocolo = comProtocolo
                ? "<protNFe><infProt><cStat>100</cStat><xMotivo>Autorizado o uso da NF-e</xMotivo></infProt></protNFe>"
                : "";
        return ("<?xml version=\"1.0\" encoding=\"UTF-8\"?>"
                + "<nfeProc xmlns=\"http://www.portalfiscal.inf.br/nfe\"><NFe><infNFe Id=\"NFe" + chave + "\" versao=\"4.00\">"
                + "<ide><dhEmi>2024-12-10T09:30:00-03:00</dhEmi></ide>"
                + "<emit><CNPJ>12345678000199</CNPJ><xNome>Transportes Alfa Ltda</xNome></emit>"
                + "<det nItem=\"1\"><prod><xProd>Diesel S10</xProd><qCom>100.0000</qCom><vUnCom>6.1990</vUnCom><vProd>619.90</vProd></prod></det>"
                + "<det nItem=\"2\"><prod><xProd>Arla 32</xProd><qCom>2.0000</qCom><vUnCom>45.0000</vUnCom><vProd>90.00</vProd></prod></det>"
                + "<total><ICMSTot><vNF>709.90</vNF></ICMSTot></total>"
                + "</infNFe></NFe>" + protocolo + "</nfeProc>").getBytes(StandardCharsets.UTF_8);
    }

    /** Corpo JSON de uma nota válida (sem vínculo com arquivo original). */
    ObjectNode notaJson(String chave) {
        ObjectNode nota = json.createObjectNode()
                .put("chaveAcesso", chave)
                .put("cnpjEmitente", "12345678000199")
                .put("fornecedor", "Transportes Alfa Ltda")
                .put("valorTotal", "709.90")
                .put("dataEmissao", "2024-12-10");
        var itens = nota.putArray("itens");
        itens.addObject().put("descricao", "Diesel S10").put("quantidade", "100.0000")
                .put("valorUnitario", "6.1990").put("valorTotal", "619.90");
        itens.addObject().put("descricao", "Arla 32").put("quantidade", "2.0000")
                .put("valorUnitario", "45.0000").put("valorTotal", "90.00");
        return nota;
    }

    /** Cadastra uma nota no tenant e devolve o JSON gravado (com ids). */
    ObjectNode criarNota(String tenant, ObjectNode nota) throws Exception {
        String resposta = mvc.perform(como(post("/api/notas"), tenant, "FINANCEIRO")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(nota)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return (ObjectNode) json.readTree(resposta);
    }
}
