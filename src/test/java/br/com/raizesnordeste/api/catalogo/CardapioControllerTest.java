package br.com.raizesnordeste.api.catalogo;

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
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class CardapioControllerTest {

    // IDs do seed: unidade 1 Recife (completa), 2 Fortaleza, 3 São Paulo (reduzida)
    private static final long CUSCUZ_CHARQUE = 3;
    private static final long CAFE = 9;
    private static final long CANJICA = 10;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Cardápio fora da época junina não mostra produto sazonal")
    void foraDaTemporada() throws Exception {
        mvc.perform(get("/unidades/1/cardapio").param("data", "2026-12-05"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unidade").value("Raízes Recife - Boa Viagem"))
                .andExpect(jsonPath("$.itens.length()").value(9))
                .andExpect(jsonPath("$.itens[*].nome", not(hasItem("Canjica Junina"))));
    }

    @Test
    @DisplayName("Cardápio na época junina inclui o produto sazonal")
    void naTemporada() throws Exception {
        mvc.perform(get("/unidades/1/cardapio").param("data", "2026-06-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(10))
                .andExpect(jsonPath("$.itens[*].nome", hasItem("Canjica Junina")));
    }

    @Test
    @DisplayName("Item sem saldo aparece como indisponível")
    void itemEsgotado() throws Exception {
        mvc.perform(get("/unidades/2/cardapio"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens[?(@.nome == 'Suco de Cajá')].disponivel").value(false))
                .andExpect(jsonPath("$.itens[?(@.nome == 'Café Coado')].disponivel").value(true));
    }

    @Test
    @DisplayName("Cardápio de unidade inexistente retorna 404")
    void unidadeInexistente() throws Exception {
        mvc.perform(get("/unidades/999/cardapio"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RECURSO_NAO_ENCONTRADO"));
    }

    @Test
    @DisplayName("GERENTE inclui produto no cardápio da própria unidade e o estoque é criado zerado")
    void gerenteIncluiNaPropriaUnidade() throws Exception {
        mvc.perform(post("/unidades/3/cardapio").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "gerente.sp@raizes.example"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"produtoId\": 10, \"preco\": 13.50}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/unidades/3/cardapio/10"))
                .andExpect(jsonPath("$.preco").value(13.50))
                .andExpect(jsonPath("$.disponivel").value(false));

        Integer saldo = jdbc.queryForObject(
                "SELECT quantidade FROM estoque WHERE unidade_id = 3 AND produto_id = ?", Integer.class, CANJICA);
        assertThat(saldo).isZero();
    }

    @Test
    @DisplayName("GERENTE de outra unidade recebe 403")
    void gerenteDeOutraUnidade() throws Exception {
        mvc.perform(post("/unidades/1/cardapio").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "gerente.sp@raizes.example"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"produtoId\": 1, \"preco\": 20.00}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACESSO_NEGADO"));
    }

    @Test
    @DisplayName("ATENDENTE não altera cardápio (403)")
    void atendenteSemPermissao() throws Exception {
        mvc.perform(put("/unidades/1/cardapio/" + CAFE).header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "atendente.recife@raizes.example"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"preco\": 1.00, \"ativo\": true}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Produto que exige cozinha completa não entra em unidade reduzida (409)")
    void cozinhaIncompativel() throws Exception {
        mvc.perform(post("/unidades/3/cardapio").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "admin@raizes.example"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"produtoId\": " + CUSCUZ_CHARQUE + ", \"preco\": 25.00}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("PRODUTO_INCOMPATIVEL_COM_UNIDADE"));
    }

    @Test
    @DisplayName("Produto já presente no cardápio retorna 409")
    void produtoRepetido() throws Exception {
        mvc.perform(post("/unidades/1/cardapio").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "gerente.recife@raizes.example"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"produtoId\": " + CAFE + ", \"preco\": 6.00}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("PRODUTO_JA_NO_CARDAPIO"));
    }

    @Test
    @DisplayName("Preço zero retorna 422 apontando o campo")
    void precoInvalido() throws Exception {
        mvc.perform(post("/unidades/1/cardapio").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "gerente.recife@raizes.example"))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"produtoId\": 1, \"preco\": 0}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("preco"));
    }

    @Test
    @DisplayName("GERENTE altera preço e depois retira o item do cardápio")
    void alterarERemover() throws Exception {
        String gerente = TokenTeste.bearer(mvc, "gerente.recife@raizes.example");
        mvc.perform(put("/unidades/1/cardapio/" + CAFE).header(HttpHeaders.AUTHORIZATION, gerente)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"preco\": 6.50, \"ativo\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preco").value(6.50));

        mvc.perform(delete("/unidades/1/cardapio/" + CAFE).header(HttpHeaders.AUTHORIZATION, gerente))
                .andExpect(status().isNoContent());

        mvc.perform(get("/unidades/1/cardapio"))
                .andExpect(jsonPath("$.itens[*].nome", not(hasItem("Café Coado"))));
    }
}
