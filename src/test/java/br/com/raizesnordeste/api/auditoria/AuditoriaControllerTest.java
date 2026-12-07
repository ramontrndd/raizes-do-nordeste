package br.com.raizesnordeste.api.auditoria;

import br.com.raizesnordeste.TestcontainersConfiguration;
import br.com.raizesnordeste.TokenTeste;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class AuditoriaControllerTest {

    @Autowired
    private MockMvc mvc;

    private long pedidoCancelado() throws Exception {
        String maria = TokenTeste.bearer(mvc, "maria@cliente.example");
        String corpo = mvc.perform(post("/pedidos").header(HttpHeaders.AUTHORIZATION, maria)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"unidadeId": 1, "canalPedido": "APP", "formaPagamento": "PIX",
                                 "itens": [{"produtoId": 9, "quantidade": 1}]}"""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(corpo, "$.id")).longValue();
        mvc.perform(post("/pedidos/" + id + "/cancelar").header(HttpHeaders.AUTHORIZATION, maria)
                        .header("X-Request-Id", "auditoria-teste")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \"Desisti\"}"))
                .andExpect(status().isOk());
        return id;
    }

    @Test
    @DisplayName("ADMIN consulta a trilha filtrando por ação e entidade, com detalhes em JSON e requestId")
    void consultaFiltrada() throws Exception {
        long id = pedidoCancelado();
        mvc.perform(get("/auditoria").param("acao", "pedido_cancelado").param("entidade", "PEDIDO")
                        .param("entidadeId", String.valueOf(id))
                        .header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "admin@raizes.example")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItens").value(1))
                .andExpect(jsonPath("$.itens[0].usuarioId").value(6))
                .andExpect(jsonPath("$.itens[0].detalhes.statusAnterior").value("AGUARDANDO_PAGAMENTO"))
                .andExpect(jsonPath("$.itens[0].detalhes.motivo").value("Desisti"))
                .andExpect(jsonPath("$.itens[0].requestId").value("auditoria-teste"));
    }

    @Test
    @DisplayName("Mais recentes primeiro e filtro por período")
    void ordemEPeriodo() throws Exception {
        long id = pedidoCancelado();
        String admin = TokenTeste.bearer(mvc, "admin@raizes.example");
        String hoje = LocalDate.now(ZoneId.of("America/Sao_Paulo")).toString();

        mvc.perform(get("/auditoria").param("entidade", "PEDIDO").param("entidadeId", String.valueOf(id))
                        .param("de", hoje).param("ate", hoje).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.totalItens").value(2))
                .andExpect(jsonPath("$.itens[0].acao").value("PEDIDO_CANCELADO"))
                .andExpect(jsonPath("$.itens[1].acao").value("PEDIDO_CRIADO"));

        mvc.perform(get("/auditoria").param("ate", "2020-01-01").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.totalItens").value(0));
    }

    @Test
    @DisplayName("Período invertido retorna 422; gerente recebe 403; sem token 401")
    void errosDeAcessoEValidacao() throws Exception {
        mvc.perform(get("/auditoria").param("de", "2026-12-10").param("ate", "2026-12-01")
                        .header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "admin@raizes.example")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("ate"));
        mvc.perform(get("/auditoria").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "gerente.recife@raizes.example")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/auditoria"))
                .andExpect(status().isUnauthorized());
    }
}
