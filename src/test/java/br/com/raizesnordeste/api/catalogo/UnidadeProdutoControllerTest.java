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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
class UnidadeProdutoControllerTest {

    private static final String PRODUTO_NOVO = """
            {"nome": "Pamonha Doce", "descricao": "Pamonha de milho verde", "categoria": "SOBREMESA",
             "exigeCozinhaCompleta": false}""";

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("Listagem de unidades é pública e paginada")
    void listarUnidades() throws Exception {
        mvc.perform(get("/unidades"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(3))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.limit").value(20))
                .andExpect(jsonPath("$.totalItens").value(3));
    }

    @Test
    @DisplayName("Paginação de produtos respeita page e limit")
    void paginacaoProdutos() throws Exception {
        mvc.perform(get("/produtos").param("page", "2").param("limit", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(3))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.totalItens").value(10))
                .andExpect(jsonPath("$.totalPaginas").value(4));
    }

    @Test
    @DisplayName("limit acima de 100 retorna 422 apontando o parâmetro")
    void limiteInvalido() throws Exception {
        mvc.perform(get("/produtos").param("limit", "101"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("VALIDACAO"))
                .andExpect(jsonPath("$.details[0].field").value("limit"));
    }

    @Test
    @DisplayName("Filtro por categoria retorna apenas os produtos da categoria")
    void filtroCategoria() throws Exception {
        mvc.perform(get("/produtos").param("categoria", "TAPIOCA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalItens").value(2))
                .andExpect(jsonPath("$.itens[0].categoria").value("TAPIOCA"));
    }

    @Test
    @DisplayName("Produto inexistente retorna 404 no padrão de erro")
    void produtoInexistente() throws Exception {
        mvc.perform(get("/produtos/9999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RECURSO_NAO_ENCONTRADO"));
    }

    @Test
    @DisplayName("ADMIN cadastra produto (201) e nome repetido retorna 409")
    void adminCadastraProduto() throws Exception {
        String admin = TokenTeste.bearer(mvc, "admin@raizes.example");
        mvc.perform(post("/produtos").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUTO_NOVO))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern("/produtos/\\d+")))
                .andExpect(jsonPath("$.nome").value("Pamonha Doce"))
                .andExpect(jsonPath("$.ativo").value(true));

        mvc.perform(post("/produtos").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUTO_NOVO.replace("Pamonha Doce", "pamonha doce")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("PRODUTO_JA_CADASTRADO"));
    }

    @Test
    @DisplayName("GERENTE não cadastra produto no catálogo da rede (403)")
    void gerenteNaoCadastraProduto() throws Exception {
        mvc.perform(post("/produtos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "gerente.recife@raizes.example"))
                        .contentType(MediaType.APPLICATION_JSON).content(PRODUTO_NOVO))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error").value("ACESSO_NEGADO"));
    }

    @Test
    @DisplayName("Cadastro de produto sem token retorna 401")
    void cadastroSemToken() throws Exception {
        mvc.perform(post("/produtos").contentType(MediaType.APPLICATION_JSON).content(PRODUTO_NOVO))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("NAO_AUTENTICADO"));
    }

    @Test
    @DisplayName("Período sazonal invertido retorna 422")
    void periodoSazonalInvalido() throws Exception {
        mvc.perform(post("/produtos").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "admin@raizes.example"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nome": "Milho Cozido", "categoria": "SALGADO", "exigeCozinhaCompleta": false,
                                 "disponivelDe": "2027-07-31", "disponivelAte": "2027-06-01"}"""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("disponivelAte"));
    }

    @Test
    @DisplayName("ADMIN cadastra unidade e horário de fechamento antes da abertura retorna 422")
    void adminCadastraUnidade() throws Exception {
        String admin = TokenTeste.bearer(mvc, "admin@raizes.example");
        String unidade = """
                {"nome": "Raízes Salvador - Barra", "cidade": "Salvador", "uf": "ba", "regiao": "NORDESTE",
                 "tipoCozinha": "COMPLETA", "horarioAbertura": "07:00", "horarioFechamento": "%s"}""";

        mvc.perform(post("/unidades").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content(unidade.formatted("22:00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.uf").value("BA"))
                .andExpect(jsonPath("$.ativa").value(true));

        mvc.perform(post("/unidades").header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON).content(unidade.formatted("06:00")))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("horarioFechamento"));
    }

    @Test
    @DisplayName("Região inválida retorna 422 listando os valores aceitos")
    void regiaoInvalida() throws Exception {
        mvc.perform(post("/unidades").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "admin@raizes.example"))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nome": "X", "cidade": "Y", "uf": "BA", "regiao": "LESTE", "tipoCozinha": "COMPLETA",
                                 "horarioAbertura": "07:00", "horarioFechamento": "22:00"}"""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("regiao"));
    }

    @Test
    @DisplayName("Unidade desativada some da listagem")
    void desativarUnidade() throws Exception {
        mvc.perform(delete("/unidades/2").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, "admin@raizes.example")))
                .andExpect(status().isNoContent());

        mvc.perform(get("/unidades"))
                .andExpect(jsonPath("$.totalItens").value(2));
    }
}
