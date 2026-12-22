package com.transjobes.leitor.seguranca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

/** Formula injection no .xlsx, integridade da guarda, SQL/JPQL injection e vazamento de erros. */
class ExportacaoEInjecaoTest extends SegurancaTestBase {

    private static final String[] PAYLOADS = {
        "=SUM(1,1)", "+SUM(1,1)", "-2+3+cmd|' /C calc'!A0", "@SUM(1,1)", "\t=1+1", "\r=1+1",
        "=HYPERLINK(\"http://exemplo.invalid\",\"clique\")"
    };

    @Test
    void celulasComFormulaSaoGravadasComoTextoNeutralizado() throws Exception {
        String tenant = "formula-" + System.nanoTime();
        for (String payload : PAYLOADS) {
            ObjectNode nota = notaJson(chaveValida()).put("fornecedor", payload).put("jobOs", "OS-1");
            ((ObjectNode) nota.get("itens").get(0)).put("descricao", payload);
            criarNota(tenant, nota);
        }

        try (XSSFWorkbook planilha = exportar(tenant)) {
            List<String> textos = new ArrayList<>();
            for (Sheet aba : planilha) {
                for (Row linha : aba) {
                    for (Cell celula : linha) {
                        assertThat(celula.getCellType()).as("célula %s!%s", aba.getSheetName(), celula.getAddress())
                                .isNotEqualTo(CellType.FORMULA);
                        if (celula.getCellType() == CellType.STRING) {
                            textos.add(celula.getStringCellValue());
                        }
                    }
                }
            }
            for (String payload : PAYLOADS) {
                assertThat(textos).as("payload %s", payload.replace("\t", "\\t").replace("\r", "\\r"))
                        .contains("'" + payload);
            }
            assertThat(textos).noneMatch(t -> !t.isEmpty() && "=+-@\t\r".indexOf(t.charAt(0)) >= 0);
        }
    }

    @Test
    void planilhaNaoTemColunasDeDadosPessoaisNemExpoeTenant() throws Exception {
        String tenant = "lgpd-" + System.nanoTime();
        criarNota(tenant, notaJson(chaveValida()));
        try (XSSFWorkbook planilha = exportar(tenant)) {
            for (Sheet aba : planilha) {
                Row cabecalho = aba.getRow(0);
                for (Cell celula : cabecalho) {
                    assertThat(celula.getStringCellValue().toLowerCase())
                            .doesNotContain("cpf", "endereço", "banco", "agência", "token", "senha");
                }
            }
        }
    }

    @Test
    void exportacaoNaoAlteraOArquivoOriginalGuardado() throws Exception {
        String tenant = "guarda-" + System.nanoTime();
        byte[] xml = xmlNfe(chaveValida(), true);
        String lida = mvc.perform(upload(tenant, "original.xml", "text/xml", xml))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        ObjectNode nota = (ObjectNode) json.readTree(lida);
        nota.remove("status");
        nota.remove("alertas");
        criarNota(tenant, nota);

        exportar(tenant).close();

        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(xml));
        try (Stream<Path> arquivos = Files.walk(guarda.resolve(tenant))) {
            Path guardado = arquivos.filter(Files::isRegularFile).findFirst().orElseThrow();
            assertThat(guardado.getFileName().toString()).isEqualTo(hash + ".xml");
            assertThat(Files.readAllBytes(guardado)).isEqualTo(xml);
            assertThat(Files.isWritable(guardado)).isFalse();
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"' OR '1'='1", "%' UNION SELECT tenant_id FROM notas_fiscais --", "1; DROP TABLE notas_fiscais",
        "\\' OR 1=1 --", "%", "_"})
    void buscaComPayloadDeSqlNaoVazaDadosDeOutroTenant(String payload) throws Exception {
        String tenantVazio = "sqli-" + System.nanoTime();
        criarNota(TENANT_A, notaJson(chaveValida()));
        mvc.perform(como(get("/api/notas").param("termo", payload), tenantVazio, "OPERADOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(como(get("/api/notas/exportar").param("busca", payload), tenantVazio, "ADMIN"))
                .andExpect(status().isNoContent());
        // A tabela continua existindo.
        mvc.perform(como(get("/api/notas"), TENANT_A, "OPERADOR")).andExpect(status().isOk());
    }

    @Test
    void errosNaoVazamStackTraceSqlNemNomesDeClasse() throws Exception {
        List<String> corpos = new ArrayList<>();
        corpos.add(mvc.perform(como(post("/api/notas"), TENANT_A, "FINANCEIRO")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"valorTotal\": \"abc\", "))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        corpos.add(mvc.perform(como(get("/api/notas/abc"), TENANT_A, "OPERADOR"))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        corpos.add(mvc.perform(como(get("/api/notas").param("status", "XYZ"), TENANT_A, "OPERADOR"))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        corpos.add(mvc.perform(upload(TENANT_A, "quebrado.xml", "text/xml", "<nfeProc><infNFe".getBytes()))
                .andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        corpos.add(mvc.perform(como(get("/api/notas/999999999"), TENANT_A, "OPERADOR"))
                .andExpect(status().isNotFound()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));

        for (String corpo : corpos) {
            assertThat(corpo).doesNotContainIgnoringCase("exception")
                    .doesNotContain("at com.", "at org.", "org.hibernate", "SQL", "jackson", "trace", "XMLParser");
        }
    }

    private XSSFWorkbook exportar(String tenant) throws Exception {
        MvcResult inicio = mvc.perform(como(get("/api/notas/exportar").param("incluirItens", "true"), tenant, "FINANCEIRO"))
                .andExpect(request().asyncStarted()).andReturn();
        byte[] arquivo = mvc.perform(asyncDispatch(inicio))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        return new XSSFWorkbook(new ByteArrayInputStream(arquivo));
    }
}
