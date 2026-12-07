package br.com.raizesnordeste.api.fidelidade;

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

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class FidelidadeLgpdTest {

    // Seed: Maria (6) consentiu com a fidelidade; João (7) não. Tapioca (1) custa R$ 22,90 em Recife
    private static final String MARIA = "maria@cliente.example";
    private static final String JOAO = "joao@cliente.example";
    private static final String ADMIN = "admin@raizes.example";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    private ResultActions novoPedido(String email, int quantidadeTapioca, Integer pontos) throws Exception {
        String resgate = pontos == null ? "" : ", \"pontosResgatar\": " + pontos;
        return mvc.perform(post("/pedidos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, email))
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"unidadeId": 1, "canalPedido": "APP", "formaPagamento": "PIX",
                         "itens": [{"produtoId": 1, "quantidade": %d}]%s}""".formatted(quantidadeTapioca, resgate)));
    }

    private long pedidoPago(String email, int quantidadeTapioca, Integer pontos) throws Exception {
        String corpo = novoPedido(email, quantidadeTapioca, pontos).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(corpo, "$.id")).longValue();
        mvc.perform(post("/pedidos/" + id + "/pagamentos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, email))
                        .header("Idempotency-Key", UUID.randomUUID().toString()))
                .andExpect(status().isCreated());
        return id;
    }

    private ResultActions saldo(String email) throws Exception {
        return mvc.perform(get("/fidelidade/saldo").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, email)));
    }

    private int contarAuditoria(String acao) {
        em.flush();
        return jdbc.queryForObject("SELECT count(*) FROM auditoria_log WHERE acao = ?", Integer.class, acao);
    }

    @Test
    @DisplayName("Pagamento aprovado credita 1 ponto por real para cliente com consentimento")
    void creditoDePontos() throws Exception {
        long id = pedidoPago(MARIA, 5, null);

        saldo(MARIA).andExpect(status().isOk())
                .andExpect(jsonPath("$.pontos").value(114))
                .andExpect(jsonPath("$.valorEmReais").value(5.00))
                .andExpect(jsonPath("$.participante").value(true));
        mvc.perform(get("/fidelidade/extrato").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA)))
                .andExpect(jsonPath("$.itens[0].tipo").value("CREDITO"))
                .andExpect(jsonPath("$.itens[0].pedidoId").value(id));
    }

    @Test
    @DisplayName("Cliente sem consentimento não acumula pontos")
    void semConsentimentoSemPontos() throws Exception {
        pedidoPago(JOAO, 5, null);
        saldo(JOAO).andExpect(jsonPath("$.pontos").value(0)).andExpect(jsonPath("$.participante").value(false));
    }

    @Test
    @DisplayName("Resgate aplica desconto, pagamento credita sobre o valor pago e cancelamento estorna tudo")
    void resgateEEstorno() throws Exception {
        pedidoPago(MARIA, 5, null);

        String corpo = novoPedido(MARIA, 1, 100)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subtotal").value(22.90))
                .andExpect(jsonPath("$.desconto").value(5.00))
                .andExpect(jsonPath("$.total").value(17.90))
                .andExpect(jsonPath("$.pontosResgatados").value(100))
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(corpo, "$.id")).longValue();
        saldo(MARIA).andExpect(jsonPath("$.pontos").value(14));

        mvc.perform(post("/pedidos/" + id + "/pagamentos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, MARIA))
                        .header("Idempotency-Key", "resgate-" + id))
                .andExpect(status().isCreated());
        saldo(MARIA).andExpect(jsonPath("$.pontos").value(31));

        mvc.perform(post("/pedidos/" + id + "/cancelar")
                        .header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "atendente.recife@raizes.example"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\": \"Troca de pedido\"}"))
                .andExpect(status().isOk());
        saldo(MARIA).andExpect(jsonPath("$.pontos").value(114));
    }

    @Test
    @DisplayName("Resgate sem saldo (409), fora do múltiplo (422), acima de 50% (422) e sem consentimento (409)")
    void resgateInvalido() throws Exception {
        novoPedido(MARIA, 1, 100)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("PONTOS_INSUFICIENTES"));
        novoPedido(MARIA, 1, 150)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("pontosResgatar"));
        novoPedido(MARIA, 1, 500)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].issue").value("O desconto não pode passar de 50% do valor do pedido."));
        novoPedido(JOAO, 1, 100)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("CONSENTIMENTO_FIDELIDADE_AUSENTE"));
    }

    @Test
    @DisplayName("Revogar o consentimento apaga a data de nascimento e interrompe o acúmulo de pontos")
    void revogarConsentimento() throws Exception {
        String maria = TokenTeste.bearer(mvc, MARIA);
        mvc.perform(post("/usuarios/me/consentimentos").header(HttpHeaders.AUTHORIZATION, maria)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"finalidade\": \"FIDELIDADE\", \"concedido\": false}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.concedido").value(false))
                .andExpect(jsonPath("$.versaoTermo").value("1.0"));

        mvc.perform(get("/usuarios/me").header(HttpHeaders.AUTHORIZATION, maria))
                .andExpect(jsonPath("$.consentimentoFidelidade").value(false))
                .andExpect(jsonPath("$.dataNascimento").doesNotExist());
        mvc.perform(get("/usuarios/me/consentimentos").header(HttpHeaders.AUTHORIZATION, maria))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].concedido").value(false));

        pedidoPago(MARIA, 5, null);
        saldo(MARIA).andExpect(jsonPath("$.pontos").value(0));
        assertThat(contarAuditoria("CONSENTIMENTO_REVOGADO")).isEqualTo(1);
    }

    @Test
    @DisplayName("Cliente exclui a conta: dados anonimizados, token invalidado e pedidos preservados")
    void anonimizarPropriaConta() throws Exception {
        long pedido = pedidoPago(JOAO, 1, null);
        String joao = TokenTeste.bearer(mvc, JOAO);

        mvc.perform(delete("/usuarios/me").header(HttpHeaders.AUTHORIZATION, joao))
                .andExpect(status().isNoContent());

        mvc.perform(get("/usuarios/me").header(HttpHeaders.AUTHORIZATION, joao))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("TOKEN_INVALIDO"));
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"joao@cliente.example\", \"senha\": \"Senha@123\"}"))
                .andExpect(status().isUnauthorized());

        Map<String, Object> usuario = jdbc.queryForMap(
                "SELECT nome, email, telefone, ativo, anonimizado_em FROM usuario WHERE id = 7");
        assertThat(usuario.get("nome")).isEqualTo("Cliente anonimizado");
        assertThat(usuario.get("email")).isEqualTo("anonimizado-7@anonimizado.invalid");
        assertThat(usuario.get("ativo")).isEqualTo(false);
        assertThat(usuario.get("anonimizado_em")).isNotNull();
        assertThat(jdbc.queryForObject("SELECT cliente_id FROM pedido WHERE id = ?", Long.class, pedido)).isEqualTo(7L);
        assertThat(contarAuditoria("USUARIO_ANONIMIZADO")).isEqualTo(1);
    }

    @Test
    @DisplayName("Consulta de dados pessoais pelo ADMIN é auditada; GERENTE recebe 403")
    void consultaAuditada() throws Exception {
        mvc.perform(get("/usuarios/6").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("maria@cliente.example"));
        em.flush();
        assertThat(jdbc.queryForObject(
                "SELECT usuario_id FROM auditoria_log WHERE acao = 'DADOS_PESSOAIS_CONSULTADOS' AND entidade_id = '6'", Long.class))
                .isEqualTo(1L);

        mvc.perform(get("/usuarios/6").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "gerente.recife@raizes.example")))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("ADMIN anonimiza cliente; funcionário e cliente já anonimizado retornam 409")
    void anonimizacaoPeloAdmin() throws Exception {
        String admin = TokenTeste.bearer(mvc, ADMIN);
        mvc.perform(post("/usuarios/6/anonimizacao").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isNoContent());
        mvc.perform(post("/usuarios/6/anonimizacao").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("USUARIO_JA_ANONIMIZADO"));
        mvc.perform(post("/usuarios/2/anonimizacao").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("ANONIMIZACAO_NAO_PERMITIDA"));

        em.flush();
        assertThat(jdbc.queryForObject(
                "SELECT count(*) FROM consentimento WHERE usuario_id = 6 AND NOT concedido", Integer.class)).isEqualTo(1);
    }

    @Test
    @DisplayName("Saldo de pontos é exclusivo do cliente (403 para funcionário)")
    void saldoSoParaCliente() throws Exception {
        saldo("atendente.recife@raizes.example").andExpect(status().isForbidden());
    }
}
