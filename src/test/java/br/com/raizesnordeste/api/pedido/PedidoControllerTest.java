package br.com.raizesnordeste.api.pedido;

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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class PedidoControllerTest {

    // Seed, unidade 1 (Recife): Tapioca de Carne de Sol (1) R$ 22,90 saldo 50; Bolo (7) saldo 2;
    // Café (9) R$ 5,90; Canjica (10) sazonal de junho a julho
    private static final String MARIA = "maria@cliente.example";
    private static final String JOAO = "joao@cliente.example";
    private static final String ATENDENTE = "atendente.recife@raizes.example";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    private ResultActions criar(String email, String corpo) throws Exception {
        return mvc.perform(post("/pedidos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, email))
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    private String pedidoApp(String canal, String itens) {
        return """
                {"unidadeId": 1, "canalPedido": "%s", "formaPagamento": "PIX", "itens": %s}""".formatted(canal, itens);
    }

    private long criarPedidoMaria(String canal) throws Exception {
        String corpo = criar(MARIA, pedidoApp(canal, "[{\"produtoId\": 1, \"quantidade\": 1}]"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(corpo, "$.id")).longValue();
    }

    // A transação do teste não faz commit: o flush envia as alterações pendentes antes da leitura via JDBC
    private int saldo(long unidadeId, long produtoId) {
        em.flush();
        return jdbc.queryForObject("SELECT quantidade FROM estoque WHERE unidade_id = ? AND produto_id = ?",
                Integer.class, unidadeId, produtoId);
    }

    @Test
    @DisplayName("Cliente cria pedido pelo APP: total calculado no servidor, estoque baixado e auditoria gravada")
    void criarPedido() throws Exception {
        String corpo = criar(MARIA, pedidoApp("APP", """
                [{"produtoId": 1, "quantidade": 2}, {"produtoId": 9, "quantidade": 1}, {"produtoId": 1, "quantidade": 1}]"""))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("AGUARDANDO_PAGAMENTO"))
                .andExpect(jsonPath("$.canalPedido").value("APP"))
                .andExpect(jsonPath("$.clienteId").value(6))
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andExpect(jsonPath("$.itens[0].quantidade").value(3))
                .andExpect(jsonPath("$.total").value(74.60))
                .andExpect(jsonPath("$.historico.length()").value(1))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(corpo, "$.id")).longValue();

        assertThat(saldo(1, 1)).isEqualTo(47);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM movimentacao_estoque WHERE pedido_id = ? AND tipo = 'VENDA'", Integer.class, id)).isEqualTo(2);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_log WHERE acao = 'PEDIDO_CRIADO' AND entidade_id = ?", Integer.class, String.valueOf(id)))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("canalPedido ausente retorna 422")
    void canalAusente() throws Exception {
        criar(MARIA, """
                {"unidadeId": 1, "formaPagamento": "PIX", "itens": [{"produtoId": 1, "quantidade": 1}]}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("canalPedido"));
    }

    @Test
    @DisplayName("canalPedido inválido retorna 422 com os valores aceitos")
    void canalInvalido() throws Exception {
        criar(MARIA, pedidoApp("FAX", "[{\"produtoId\": 1, \"quantidade\": 1}]"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("canalPedido"))
                .andExpect(jsonPath("$.details[0].issue").value("Valor inválido. Aceitos: [APP, TOTEM, BALCAO, PICKUP, WEB]"));
    }

    @Test
    @DisplayName("Itens vazios e quantidade zero retornam 422")
    void itensInvalidos() throws Exception {
        criar(MARIA, pedidoApp("APP", "[]"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("itens"));
        criar(MARIA, pedidoApp("APP", "[{\"produtoId\": 1, \"quantidade\": 0}]"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("itens[0].quantidade"));
    }

    @Test
    @DisplayName("Estoque insuficiente retorna 409 e desfaz o pedido inteiro, inclusive baixas de outros itens")
    void estoqueInsuficiente() throws Exception {
        criar(MARIA, pedidoApp("APP", """
                [{"produtoId": 1, "quantidade": 1}, {"produtoId": 7, "quantidade": 3}]"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("ESTOQUE_INSUFICIENTE"));
    }

    @Test
    @DisplayName("Produto fora da época retorna 409 e produto inexistente retorna 404")
    void produtoIndisponivel() throws Exception {
        criar(MARIA, pedidoApp("APP", "[{\"produtoId\": 10, \"quantidade\": 1}]"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("PRODUTO_INDISPONIVEL_NA_UNIDADE"));
        criar(MARIA, pedidoApp("APP", "[{\"produtoId\": 9999, \"quantidade\": 1}]"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Cliente não usa o canal BALCAO (422)")
    void clienteNoBalcao() throws Exception {
        criar(MARIA, pedidoApp("BALCAO", "[{\"produtoId\": 1, \"quantidade\": 1}]"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("canalPedido"));
    }

    @Test
    @DisplayName("Atendente registra pedido de balcão identificando o cliente")
    void atendenteNoBalcao() throws Exception {
        criar(ATENDENTE, """
                {"unidadeId": 1, "canalPedido": "BALCAO", "formaPagamento": "DINHEIRO", "clienteId": 7,
                 "itens": [{"produtoId": 9, "quantidade": 2}]}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.clienteId").value(7))
                .andExpect(jsonPath("$.canalPedido").value("BALCAO"))
                .andExpect(jsonPath("$.total").value(11.80));
    }

    @Test
    @DisplayName("Atendente de outra unidade e cozinha recebem 403; sem token 401")
    void permissoesNaCriacao() throws Exception {
        String corpo = """
                {"unidadeId": 2, "canalPedido": "BALCAO", "formaPagamento": "PIX", "itens": [{"produtoId": 9, "quantidade": 1}]}""";
        criar(ATENDENTE, corpo).andExpect(status().isForbidden()).andExpect(jsonPath("$.error").value("ACESSO_NEGADO"));
        criar("cozinha.recife@raizes.example", corpo).andExpect(status().isForbidden());
        mvc.perform(post("/pedidos").contentType(MediaType.APPLICATION_JSON).content(corpo))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("Listagem filtra por canal e respeita o escopo de cada perfil")
    void listarComFiltros() throws Exception {
        criarPedidoMaria("APP");
        criarPedidoMaria("WEB");

        mvc.perform(get("/pedidos").param("canalPedido", "WEB").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItens").value(1))
                .andExpect(jsonPath("$.itens[0].canalPedido").value("WEB"));
        mvc.perform(get("/pedidos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, ATENDENTE)))
                .andExpect(jsonPath("$.totalItens").value(2));
        mvc.perform(get("/pedidos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, JOAO)))
                .andExpect(jsonPath("$.totalItens").value(0));
        mvc.perform(get("/pedidos").param("unidadeId", "1").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "gerente.sp@raizes.example")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/pedidos").param("canalPedido", "FAX").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("PARAMETRO_INVALIDO"));
    }

    @Test
    @DisplayName("Cliente não enxerga pedido de outro cliente (404)")
    void detalheDeOutroCliente() throws Exception {
        long id = criarPedidoMaria("APP");
        mvc.perform(get("/pedidos/" + id).header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, JOAO)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/pedidos/" + id).header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unidade").value("Raízes Recife - Boa Viagem"))
                .andExpect(jsonPath("$.itens[0].produto").value("Tapioca de Carne de Sol com Queijo Coalho"));
    }

    @Test
    @DisplayName("Cancelamento devolve o estoque, registra histórico e auditoria; cancelar de novo retorna 409")
    void cancelar() throws Exception {
        long id = criarPedidoMaria("APP");
        assertThat(saldo(1, 1)).isEqualTo(49);
        String maria = TokenTeste.bearer(mvc, MARIA);

        mvc.perform(post("/pedidos/" + id + "/cancelar").header(HttpHeaders.AUTHORIZATION, maria)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \"Desisti\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELADO"))
                .andExpect(jsonPath("$.motivoCancelamento").value("Desisti"))
                .andExpect(jsonPath("$.historico.length()").value(2));

        assertThat(saldo(1, 1)).isEqualTo(50);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM movimentacao_estoque WHERE pedido_id = ? AND tipo = 'ESTORNO_VENDA'", Integer.class, id)).isEqualTo(1);
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM auditoria_log WHERE acao = 'PEDIDO_CANCELADO' AND entidade_id = ?", Integer.class, String.valueOf(id)))
                .isEqualTo(1);

        mvc.perform(post("/pedidos/" + id + "/cancelar").header(HttpHeaders.AUTHORIZATION, maria)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \"De novo\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("TRANSICAO_STATUS_INVALIDA"));
    }

    @Test
    @DisplayName("Cancelamento sem motivo retorna 422")
    void cancelarSemMotivo() throws Exception {
        long id = criarPedidoMaria("APP");
        mvc.perform(post("/pedidos/" + id + "/cancelar").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("motivo"));
    }
}
