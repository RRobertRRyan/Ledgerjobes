package com.transjobes.leitor.seguranca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.http.MediaType;

/** Upload e parsing: XXE, Billion Laughs, MIME spoofing, path traversal, limites e procedência. */
class UploadSegurancaTest extends SegurancaTestBase {

    private static byte[] b(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void xxeComEntidadeExternaEBloqueadoSemVazarArquivoNemDetalheDoParser() throws Exception {
        byte[] xxe = b("<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>"
                + "<nfeProc><infNFe Id=\"NFe1\"><emit><xNome>&e;</xNome></emit></infNFe></nfeProc>");
        String corpo = mvc.perform(upload(TENANT_A, "nota.xml", "text/xml", xxe))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertThat(corpo).doesNotContain("root:").doesNotContain("disallow-doctype-decl").doesNotContain("apache");
    }

    @Test
    @Timeout(5)
    void billionLaughsERecusadoRapidamente() throws Exception {
        byte[] bomba = b("<?xml version=\"1.0\"?><!DOCTYPE l [<!ENTITY a \"aaaaaaaaaa\">"
                + "<!ENTITY b \"&a;&a;&a;&a;&a;&a;&a;&a;&a;&a;\"><!ENTITY c \"&b;&b;&b;&b;&b;&b;&b;&b;&b;&b;\">"
                + "<!ENTITY d \"&c;&c;&c;&c;&c;&c;&c;&c;&c;&c;\"><!ENTITY e \"&d;&d;&d;&d;&d;&d;&d;&d;&d;&d;\">]><r>&e;</r>");
        mvc.perform(upload(TENANT_A, "bomba.xml", "text/xml", bomba)).andExpect(status().isBadRequest());
    }

    @Test
    void arquivoVazioRetorna400() throws Exception {
        mvc.perform(upload(TENANT_A, "vazio.xml", "text/xml", new byte[0])).andExpect(status().isBadRequest());
    }

    @Test
    void extensaoNaoSuportadaRetorna400() throws Exception {
        mvc.perform(upload(TENANT_A, "programa.exe", "application/octet-stream", b("MZ\u0090")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void conteudoDiferenteDaExtensaoERecusadoENaoEGuardado() throws Exception {
        long antes = arquivosGuardados(TENANT_A);
        mvc.perform(upload(TENANT_A, "foto.png", "image/png", b("<html><script>alert(1)</script></html>")))
                .andExpect(status().isBadRequest());
        mvc.perform(upload(TENANT_A, "nota.pdf", "application/pdf", b("MZ\u0090\u0000executavel")))
                .andExpect(status().isBadRequest());
        mvc.perform(upload(TENANT_A, "nota.xml", "text/xml", b("<!DOCTYPE html><html><script>x</script></html>")))
                .andExpect(status().isBadRequest());
        assertThat(arquivosGuardados(TENANT_A)).isEqualTo(antes);
    }

    @Test
    void pdfEPngVerdadeirosSaoAceitos() throws Exception {
        mvc.perform(upload(TENANT_A, "danfe.pdf", "application/pdf", b("%PDF-1.7\nchave " + chaveValida())))
                .andExpect(status().isOk());
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        mvc.perform(upload(TENANT_A, "foto.png", "image/png", png)).andExpect(status().isOk());
    }

    @Test
    void nomeComPathTraversalEhReduzidoAoNomeBaseEArquivoFicaDentroDaGuarda() throws Exception {
        mvc.perform(upload(TENANT_A, "../../etc/passwd.xml", "text/xml", xmlNfe(chaveValida(), false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.arquivoNome").value("passwd.xml"));
        mvc.perform(upload(TENANT_A, "..\\..\\windows\\win.xml", "text/xml", xmlNfe(chaveValida(), false)))
                .andExpect(jsonPath("$.arquivoNome").value("win.xml"));
        try (Stream<Path> todos = Files.walk(guarda)) {
            assertThat(todos.filter(Files::isRegularFile))
                    .allMatch(p -> p.toAbsolutePath().normalize().startsWith(guarda.toAbsolutePath().normalize()));
        }
    }

    @Test
    void nomeDeArquivoMuitoLongoNaoGeraErroNemArquivoOrfao() throws Exception {
        mvc.perform(upload(TENANT_A, "a".repeat(400) + ".xml", "text/xml", xmlNfe(chaveValida(), false)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.arquivoNome").value(org.hamcrest.Matchers.endsWith(".xml")));
    }

    @Test
    void mesmoArquivoEnviadoVariasVezesEGuardadoUmaVez() throws Exception {
        byte[] xml = xmlNfe(chaveValida(), false);
        long antes = arquivosGuardados(TENANT_A);
        for (int i = 0; i < 3; i++) {
            mvc.perform(upload(TENANT_A, "repetida.xml", "text/xml", xml)).andExpect(status().isOk());
        }
        assertThat(arquivosGuardados(TENANT_A)).isEqualTo(antes + 1);
    }

    /** Procedência: evento fiscal e nome do arquivo vêm da guarda, não do corpo da requisição. */
    @Test
    void eventoFiscalENomeDoArquivoNaoPodemSerForjadosPeloCliente() throws Exception {
        // Sem arquivo vinculado: campos forjados são descartados.
        ObjectNode forjada = notaJson(chaveValida())
                .put("eventoFiscal", "100 - Autorizado o uso da NF-e")
                .put("arquivoNome", "original-sefaz.xml");
        ObjectNode salva = criarNota(TENANT_A, forjada);
        assertThat(salva.get("eventoFiscal").isNull()).isTrue();
        assertThat(salva.get("arquivoNome").isNull()).isTrue();

        // Com arquivo sem protocolo: o evento continua vazio mesmo que o cliente o envie.
        String chave = chaveValida();
        String lida = mvc.perform(upload(TENANT_A, "sem-protocolo.xml", "text/xml", xmlNfe(chave, false)))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        ObjectNode nota = (ObjectNode) json.readTree(lida);
        nota.remove("status");
        nota.remove("alertas");
        nota.put("eventoFiscal", "100 - Autorizado o uso da NF-e");
        nota.put("arquivoNome", "outro-nome.xml");
        ObjectNode gravada = criarNota(TENANT_A, nota);
        assertThat(gravada.get("eventoFiscal").isNull()).isTrue();
        assertThat(gravada.get("arquivoNome").asText()).isEqualTo("sem-protocolo.xml");

        // O mesmo arquivo original não pode ser vinculado a uma segunda nota.
        nota.put("chaveAcesso", chaveValida());
        mvc.perform(como(post("/api/notas"), TENANT_A, "FINANCEIRO")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(nota)))
                .andExpect(status().isBadRequest());
    }

    @Test
    void hashDeArquivoDeOutroTenantNaoPodeSerVinculado() throws Exception {
        String lida = mvc.perform(upload(TENANT_A, "de-a.xml", "text/xml", xmlNfe(chaveValida(), true)))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        String hashDeA = json.readTree(lida).get("arquivoSha256").asText();
        ObjectNode notaB = notaJson(chaveValida()).put("arquivoSha256", hashDeA);
        mvc.perform(como(post("/api/notas"), TENANT_B, "FINANCEIRO")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(notaB)))
                .andExpect(status().isBadRequest());
    }

    private long arquivosGuardados(String tenant) throws Exception {
        Path pasta = guarda.resolve(tenant);
        if (!Files.exists(pasta)) {
            return 0;
        }
        try (Stream<Path> arquivos = Files.walk(pasta)) {
            return arquivos.filter(Files::isRegularFile).count();
        }
    }
}
