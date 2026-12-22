package com.transjobes.leitor.seguranca;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

/** Broken Access Control / IDOR entre tenants e por perfil. */
class ControleAcessoMultiTenantTest extends SegurancaTestBase {

    @Test
    void tenantBNaoLeAlteraNemExcluiNotaDoTenantA() throws Exception {
        ObjectNode notaA = criarNota(TENANT_A, notaJson(chaveValida()));
        long id = notaA.get("id").asLong();

        mvc.perform(como(get("/api/notas/" + id), TENANT_B, "ADMIN"))
                .andExpect(status().isNotFound());
        mvc.perform(como(put("/api/notas/" + id), TENANT_B, "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(notaA)))
                .andExpect(status().isNotFound());
        mvc.perform(como(delete("/api/notas/" + id), TENANT_B, "ADMIN"))
                .andExpect(status().isNotFound());

        // A nota de A continua intacta.
        mvc.perform(como(get("/api/notas/" + id), TENANT_A, "OPERADOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fornecedor").value("Transportes Alfa Ltda"));
    }

    @Test
    void listagemEExportacaoNaoMisturamTenants() throws Exception {
        String chave = chaveValida();
        criarNota(TENANT_A, notaJson(chave));

        mvc.perform(como(get("/api/notas").param("termo", chave), TENANT_B, "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(como(get("/api/notas/exportar").param("busca", chave), TENANT_B, "ADMIN"))
                .andExpect(status().isNoContent());
    }

    /** Regressão do IDOR em itens: enviar o id de um item de outro tenant não pode movê-lo nem alterá-lo. */
    @Test
    void idDeItemEnviadoPeloClienteEIgnorado() throws Exception {
        ObjectNode notaA = criarNota(TENANT_A, notaJson(chaveValida()));
        long idNotaA = notaA.get("id").asLong();
        long idItemA = notaA.get("itens").get(0).get("id").asLong();

        ObjectNode notaB = criarNota(TENANT_B, notaJson(chaveValida()));
        ((ObjectNode) notaB.get("itens").get(0)).put("id", idItemA).put("descricao", "ALTERADO PELA EMPRESA B");
        mvc.perform(como(put("/api/notas/" + notaB.get("id").asLong()), TENANT_B, "ADMIN")
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(notaB)));

        mvc.perform(como(get("/api/notas/" + idNotaA), TENANT_A, "OPERADOR"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andExpect(jsonPath("$.itens[0].id").value(idItemA))
                .andExpect(jsonPath("$.itens[0].descricao").value("Diesel S10"));
    }

    @Test
    void postComIdsDoClienteCriaRegistrosNovosSemErro500() throws Exception {
        ObjectNode nota = notaJson(chaveValida()).put("id", 1);
        ((ObjectNode) nota.get("itens").get(0)).put("id", 1);
        ObjectNode criada = criarNota(TENANT_A, nota);
        assertThat(criada.get("id").asLong()).isNotEqualTo(1L);
    }

    @Test
    void perfilOperadorNaoExportaRelatorioFinanceiro() throws Exception {
        criarNota(TENANT_A, notaJson(chaveValida()));
        mvc.perform(como(get("/api/notas/exportar"), TENANT_A, "OPERADOR"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/notas/exportar").header("X-Tenant-Id", TENANT_A)) // sem perfil = padrão OPERADOR
                .andExpect(status().isForbidden());
    }

    @Test
    void tenantComCaracteresDeCaminhoERecusado() throws Exception {
        mvc.perform(get("/api/notas").header("X-Tenant-Id", "../../etc"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/notas").header("X-Tenant-Id", "a' OR '1'='1"))
                .andExpect(status().isBadRequest());
    }

    /** Idempotência: 20 cadastros simultâneos da mesma chave geram exatamente 1 nota. */
    @Test
    void cadastrosSimultaneosDaMesmaChaveGeramUmaNota() throws Exception {
        String corpo = json.writeValueAsString(notaJson(chaveValida()));
        Callable<Integer> tarefa = () -> mvc.perform(como(post("/api/notas"), TENANT_A, "FINANCEIRO")
                .contentType(MediaType.APPLICATION_JSON).content(corpo)).andReturn().getResponse().getStatus();
        var pool = Executors.newFixedThreadPool(20);
        try {
            var resultados = pool.invokeAll(IntStream.range(0, 20).mapToObj(i -> tarefa).toList());
            long criadas = 0;
            for (var r : resultados) {
                int codigo = r.get();
                assertThat(codigo).isIn(201, 400, 409); // nunca 500
                if (codigo == 201) {
                    criadas++;
                }
            }
            assertThat(criadas).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    /**
     * [CRÍTICO em produção] Sem autenticação, o tenant vem de um cabeçalho que o próprio cliente
     * escolhe. Ative este teste ao implantar Spring Security + JWT.
     */
    @Test
    @Disabled("Pendente: autenticação (JWT/OAuth2). Hoje X-Tenant-Id/X-Perfil são confiados sem credencial.")
    void requisicaoSemTokenEhRecusada() throws Exception {
        mvc.perform(get("/api/notas").header("X-Tenant-Id", TENANT_A).header("X-Perfil", "ADMIN"))
                .andExpect(status().isUnauthorized());
    }
}
