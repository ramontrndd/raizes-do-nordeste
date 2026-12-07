package br.com.raizesnordeste.api.pagamento;

import br.com.raizesnordeste.TestcontainersConfiguration;
import br.com.raizesnordeste.TokenTeste;
import com.jayway.jsonpath.JsonPath;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Fluxo A: pedido, pagamento mock (aprovado, recusado, timeout, idempotência) e atualização de status. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class FluxoPedidoPagamentoTest {

    private static final String MARIA = "maria@cliente.example";
    private static final String ATENDENTE = "atendente.recife@raizes.example";
    private static final String COZINHA = "cozinha.recife@raizes.example";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    private long criarPedido() throws Exception {
        String corpo = mvc.perform(post("/pedidos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"unidadeId": 1, "canalPedido": "APP", "formaPagamento": "PIX",
                                 "itens": [{"produtoId": 1, "quantidade": 2}]}"""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corpo, "$.id")).longValue();
    }

    private ResultActions pagar(long pedidoId, String chave, String simulacao) throws Exception {
        var req = post("/pedidos/" + pedidoId + "/pagamentos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA))
                .header("Idempotency-Key", chave);
        if (simulacao != null) {
            req.contentType(MediaType.APPLICATION_JSON).content("{\"simulacao\": \"" + simulacao + "\"}");
        }
        return mvc.perform(req);
    }

    private ResultActions mudarStatus(long pedidoId, String email, String status) throws Exception {
        return mvc.perform(patch("/pedidos/" + pedidoId + "/status").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, email))
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"" + status + "\"}"));
    }

    private int contar(String sql, Object... args) {
        em.flush();
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    @DisplayName("Pagamento aprovado leva o pedido a PAGO, com histórico do sistema e auditoria")
    void pagamentoAprovado() throws Exception {
        long id = criarPedido();
        pagar(id, "chave-aprovado", null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APROVADO"))
                .andExpect(jsonPath("$.statusPedido").value("PAGO"))
                .andExpect(jsonPath("$.valor").value(45.80))
                .andExpect(jsonPath("$.transacaoExternaId").isNotEmpty());

        assertThat(contar("SELECT count(*) FROM pedido_status_historico WHERE pedido_id = ? AND status_novo = 'PAGO' AND usuario_id IS NULL", id))
                .isEqualTo(1);
        assertThat(contar("SELECT count(*) FROM auditoria_log WHERE acao = 'PAGAMENTO_APROVADO'")).isEqualTo(1);
    }

    @Test
    @DisplayName("Mesma Idempotency-Key devolve o resultado original sem nova cobrança")
    void idempotencia() throws Exception {
        long id = criarPedido();
        String primeiro = pagar(id, "chave-repetida", null).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        pagar(id, "chave-repetida", null)
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(((Number) JsonPath.read(primeiro, "$.id")).intValue()));

        assertThat(contar("SELECT count(*) FROM pagamento WHERE pedido_id = ?", id)).isEqualTo(1);
    }

    @Test
    @DisplayName("Pedido já pago não aceita nova cobrança com outra chave (409)")
    void pedidoJaPago() throws Exception {
        long id = criarPedido();
        pagar(id, "chave-1", null).andExpect(status().isCreated());
        pagar(id, "chave-2", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("PEDIDO_NAO_AGUARDA_PAGAMENTO"));
    }

    @Test
    @DisplayName("Pagamento recusado mantém o pedido aguardando e permite nova tentativa com outra chave")
    void pagamentoRecusado() throws Exception {
        long id = criarPedido();
        pagar(id, "chave-recusa", "RECUSAR")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RECUSADO"))
                .andExpect(jsonPath("$.statusPedido").value("AGUARDANDO_PAGAMENTO"))
                .andExpect(jsonPath("$.mensagem").value("Pagamento recusado pela operadora: saldo insuficiente."));

        pagar(id, "chave-nova-tentativa", "APROVAR")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.statusPedido").value("PAGO"));

        mvc.perform(get("/pedidos/" + id + "/pagamentos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("RECUSADO"))
                .andExpect(jsonPath("$[1].status").value("APROVADO"));
    }

    @Test
    @DisplayName("Timeout do gateway retorna 503, registra ERRO e a mesma chave refaz a tentativa")
    void timeoutDoGateway() throws Exception {
        long id = criarPedido();
        pagar(id, "chave-timeout", "TIMEOUT")
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error").value("GATEWAY_INDISPONIVEL"));
        assertThat(contar("SELECT count(*) FROM pagamento WHERE idempotency_key = 'chave-timeout' AND status = 'ERRO'")).isEqualTo(1);

        pagar(id, "chave-timeout", "APROVAR")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("APROVADO"));
        assertThat(contar("SELECT count(*) FROM pagamento WHERE pedido_id = ?", id)).isEqualTo(1);
    }

    @Test
    @DisplayName("Sem Idempotency-Key retorna 400; chave de outro pedido retorna 409")
    void chaveInvalida() throws Exception {
        long id = criarPedido();
        mvc.perform(post("/pedidos/" + id + "/pagamentos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("PARAMETRO_AUSENTE"))
                .andExpect(jsonPath("$.details[0].field").value("Idempotency-Key"));

        pagar(id, "chave-compartilhada", "RECUSAR").andExpect(status().isCreated());
        long outro = criarPedido();
        pagar(outro, "chave-compartilhada", null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("IDEMPOTENCY_KEY_REUTILIZADA"));
    }

    @Test
    @DisplayName("Outro cliente não paga o pedido (404)")
    void pagamentoDeOutroCliente() throws Exception {
        long id = criarPedido();
        mvc.perform(post("/pedidos/" + id + "/pagamentos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "joao@cliente.example"))
                        .header("Idempotency-Key", "chave-joao"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Fluxo completo: pago, em preparo e pronto pela cozinha, entregue pelo atendente")
    void fluxoDeStatus() throws Exception {
        long id = criarPedido();
        pagar(id, "chave-fluxo", null).andExpect(status().isCreated());

        mudarStatus(id, COZINHA, "EM_PREPARO").andExpect(status().isOk()).andExpect(jsonPath("$.status").value("EM_PREPARO"));
        mudarStatus(id, COZINHA, "PRONTO").andExpect(status().isOk());
        mudarStatus(id, COZINHA, "ENTREGUE")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACESSO_NEGADO"));
        mudarStatus(id, ATENDENTE, "ENTREGUE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENTREGUE"))
                .andExpect(jsonPath("$.historico.length()").value(5))
                .andExpect(jsonPath("$.historico[4].usuarioId").value(3));

        assertThat(contar("SELECT count(*) FROM auditoria_log WHERE acao = 'PEDIDO_STATUS_ALTERADO' AND entidade_id = ?", String.valueOf(id)))
                .isEqualTo(3);
    }

    @Test
    @DisplayName("Preparo antes do pagamento retorna 409; PAGO manual retorna 422; outra unidade 403")
    void statusInvalido() throws Exception {
        long id = criarPedido();
        mudarStatus(id, COZINHA, "EM_PREPARO")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("TRANSICAO_STATUS_INVALIDA"));
        mudarStatus(id, "gerente.recife@raizes.example", "PAGO")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("status"));
        mudarStatus(id, "gerente.sp@raizes.example", "EM_PREPARO")
                .andExpect(status().isForbidden());
        mvc.perform(patch("/pedidos/" + id + "/status").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"ENTREGUE\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Cancelar pedido pago estorna o pagamento e devolve o estoque; cliente não cancela após pagar")
    void cancelarPedidoPago() throws Exception {
        long id = criarPedido();
        pagar(id, "chave-estorno", null).andExpect(status().isCreated());

        mvc.perform(post("/pedidos/" + id + "/cancelar").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \"Desisti\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CANCELAMENTO_NAO_PERMITIDO"));

        mvc.perform(post("/pedidos/" + id + "/cancelar").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, ATENDENTE))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \"Cliente desistiu no balcão\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"));

        assertThat(contar("SELECT count(*) FROM pagamento WHERE pedido_id = ? AND status = 'ESTORNADO'", id)).isEqualTo(1);
        assertThat(contar("SELECT quantidade FROM estoque WHERE unidade_id = 1 AND produto_id = 1")).isEqualTo(50);
        assertThat(contar("SELECT count(*) FROM auditoria_log WHERE acao = 'PAGAMENTO_ESTORNADO'")).isEqualTo(1);
    }

    @Test
    @DisplayName("Pedido em preparo não pode ser cancelado (409)")
    void cancelarEmPreparo() throws Exception {
        long id = criarPedido();
        pagar(id, "chave-preparo", null).andExpect(status().isCreated());
        mudarStatus(id, COZINHA, "EM_PREPARO").andExpect(status().isOk());

        mvc.perform(post("/pedidos/" + id + "/cancelar").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, ATENDENTE))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \"Tarde demais\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("TRANSICAO_STATUS_INVALIDA"));
    }
}
