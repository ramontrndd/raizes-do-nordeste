package br.com.raizesnordeste.api.estoque;

import br.com.raizesnordeste.TestcontainersConfiguration;
import br.com.raizesnordeste.TokenTeste;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class EstoqueControllerTest {

    // Seed: Bolo de Macaxeira (7) em Recife tem saldo 2; Café Coado (9) tem 50
    private static final String GERENTE_RECIFE = "gerente.recife@raizes.example";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private ResultActions movimentar(String email, long unidadeId, String corpo) throws Exception {
        return mvc.perform(post("/unidades/" + unidadeId + "/estoque/movimentacoes")
                .header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, email))
                .header("X-Request-Id", "teste-estoque-1")
                .contentType(MediaType.APPLICATION_JSON).content(corpo));
    }

    @Test
    @DisplayName("Gerente consulta o saldo da própria unidade")
    void gerenteConsultaSaldo() throws Exception {
        mvc.perform(get("/unidades/1/estoque").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, GERENTE_RECIFE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItens").value(10))
                .andExpect(jsonPath("$.itens[?(@.produto == 'Bolo de Macaxeira')].quantidade").value(2));
    }

    @Test
    @DisplayName("Cozinha da unidade também consulta o saldo")
    void cozinhaConsultaSaldo() throws Exception {
        mvc.perform(get("/unidades/1/estoque").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "cozinha.recife@raizes.example")))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("Cliente e funcionário de outra unidade recebem 403 e sem token 401")
    void acessoNegado() throws Exception {
        mvc.perform(get("/unidades/1/estoque").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "maria@cliente.example")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACESSO_NEGADO"));
        mvc.perform(get("/unidades/1/estoque").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "gerente.sp@raizes.example")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/unidades/1/estoque"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("NAO_AUTENTICADO"));
    }

    @Test
    @DisplayName("Entrada atualiza o saldo e grava movimentação e auditoria")
    void entradaAuditada() throws Exception {
        movimentar(GERENTE_RECIFE, 1, """
                {"produtoId": 7, "tipo": "ENTRADA", "quantidade": 20, "motivo": "Recebimento do fornecedor"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.tipo").value("ENTRADA"))
                .andExpect(jsonPath("$.quantidade").value(20))
                .andExpect(jsonPath("$.saldoAnterior").value(2))
                .andExpect(jsonPath("$.saldoAtual").value(22))
                .andExpect(jsonPath("$.usuarioId").value(2));

        Map<String, Object> log = jdbc.queryForMap("""
                SELECT usuario_id, acao, entidade, request_id, detalhes->>'saldoAtual' AS saldo
                FROM auditoria_log WHERE entidade = 'ESTOQUE'""");
        assertThat(log).containsEntry("acao", "ESTOQUE_ENTRADA")
                .containsEntry("usuario_id", 2L)
                .containsEntry("request_id", "teste-estoque-1")
                .containsEntry("saldo", "22");
    }

    @Test
    @DisplayName("Saída maior que o saldo retorna 409 e não gera auditoria")
    void saidaSemSaldo() throws Exception {
        movimentar(GERENTE_RECIFE, 1, """
                {"produtoId": 7, "tipo": "SAIDA", "quantidade": 5, "motivo": "Perda"}""")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("ESTOQUE_INSUFICIENTE"));

        assertThat(jdbc.queryForObject("SELECT count(*) FROM auditoria_log WHERE entidade = 'ESTOQUE'", Integer.class)).isZero();
    }

    @Test
    @DisplayName("Ajuste de inventário registra a diferença")
    void ajuste() throws Exception {
        movimentar("admin@raizes.example", 1, """
                {"produtoId": 9, "tipo": "AJUSTE", "quantidade": 45, "motivo": "Inventário mensal"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantidade").value(-5))
                .andExpect(jsonPath("$.saldoAtual").value(45));
    }

    @Test
    @DisplayName("Tipo VENDA não pode ser lançado manualmente (422)")
    void tipoNaoPermitido() throws Exception {
        movimentar(GERENTE_RECIFE, 1, """
                {"produtoId": 9, "tipo": "VENDA", "quantidade": 1, "motivo": "x"}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("tipo"));
    }

    @Test
    @DisplayName("Motivo ausente e quantidade negativa retornam 422")
    void camposInvalidos() throws Exception {
        movimentar(GERENTE_RECIFE, 1, """
                {"produtoId": 9, "tipo": "ENTRADA", "quantidade": -1}""")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details.length()").value(2));
    }

    @Test
    @DisplayName("Produto sem estoque na unidade retorna 404")
    void produtoForaDaUnidade() throws Exception {
        movimentar("gerente.sp@raizes.example", 3, """
                {"produtoId": 10, "tipo": "ENTRADA", "quantidade": 5, "motivo": "x"}""")
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("Atendente não lança movimentação (403)")
    void atendenteSemPermissao() throws Exception {
        movimentar("atendente.recife@raizes.example", 1, """
                {"produtoId": 9, "tipo": "ENTRADA", "quantidade": 5, "motivo": "x"}""")
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Histórico filtrado por produto traz a movimentação mais recente primeiro")
    void historico() throws Exception {
        movimentar(GERENTE_RECIFE, 1, """
                {"produtoId": 7, "tipo": "ENTRADA", "quantidade": 20, "motivo": "Recebimento"}""")
                .andExpect(status().isCreated());

        mvc.perform(get("/unidades/1/estoque/movimentacoes").param("produtoId", "7")
                        .header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, GERENTE_RECIFE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItens").value(2))
                .andExpect(jsonPath("$.itens[0].motivo").value("Recebimento"))
                .andExpect(jsonPath("$.itens[1].motivo").value("Carga inicial (seed)"));
    }
}
