package br.com.raizesnordeste.api.usuario;

import br.com.raizesnordeste.TestcontainersConfiguration;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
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
class UsuarioControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Cadastro de cliente com consentimento retorna 201 e registra o consentimento")
    void cadastroComConsentimento() throws Exception {
        mvc.perform(post("/usuarios").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome": "Ana Souza", "email": "Ana@Cliente.example", "senha": "Senha@123",
                                 "telefone": "81988887777", "dataNascimento": "1995-03-20",
                                 "consentimentoFidelidade": true}"""))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/usuarios/me"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("ana@cliente.example"))
                .andExpect(jsonPath("$.perfil").value("CLIENTE"))
                .andExpect(jsonPath("$.consentimentoFidelidade").value(true))
                .andExpect(jsonPath("$.senha").doesNotExist())
                .andExpect(jsonPath("$.senhaHash").doesNotExist());

        String hash = jdbc.queryForObject("SELECT senha_hash FROM usuario WHERE email = 'ana@cliente.example'", String.class);
        assertThat(hash).startsWith("$2a$").doesNotContain("Senha@123");

        Integer consentimentos = jdbc.queryForObject("""
                SELECT count(*) FROM consentimento c JOIN usuario u ON u.id = c.usuario_id
                WHERE u.email = 'ana@cliente.example' AND c.finalidade = 'FIDELIDADE' AND c.concedido AND c.versao_termo = '1.0'
                """, Integer.class);
        assertThat(consentimentos).isEqualTo(1);
    }

    @Test
    @DisplayName("E-mail já cadastrado retorna 409 EMAIL_JA_CADASTRADO")
    void emailDuplicado() throws Exception {
        mvc.perform(post("/usuarios").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome": "Outra Maria", "email": "maria@cliente.example", "senha": "Senha@123"}"""))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("EMAIL_JA_CADASTRADO"));
    }

    @Test
    @DisplayName("Formato inválido (e-mail e senha fraca) retorna 422 com cada campo nos detalhes")
    void formatoInvalido() throws Exception {
        mvc.perform(post("/usuarios").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome": "Teste", "email": "nao-e-email", "senha": "123"}"""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("VALIDACAO"))
                .andExpect(jsonPath("$.details[?(@.field == 'email')]").exists())
                .andExpect(jsonPath("$.details[?(@.field == 'senha')]").exists());
    }

    @Test
    @DisplayName("Data de nascimento sem consentimento é recusada (minimização LGPD)")
    void dataNascimentoSemConsentimento() throws Exception {
        mvc.perform(post("/usuarios").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome": "Pedro", "email": "pedro@cliente.example", "senha": "Senha@123",
                                 "dataNascimento": "1990-01-01", "consentimentoFidelidade": false}"""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.details[0].field").value("dataNascimento"));
    }

    @Test
    @DisplayName("GET /usuarios/me sem token retorna 401 NAO_AUTENTICADO no formato padrão")
    void meSemToken() throws Exception {
        mvc.perform(get("/usuarios/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("NAO_AUTENTICADO"))
                .andExpect(jsonPath("$.path").value("/usuarios/me"))
                .andExpect(jsonPath("$.requestId").exists());
    }

    @Test
    @DisplayName("GET /usuarios/me com token inválido retorna 401 TOKEN_INVALIDO")
    void meTokenInvalido() throws Exception {
        mvc.perform(get("/usuarios/me").header("Authorization", "Bearer token.invalido.xyz"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("TOKEN_INVALIDO"));
    }

    @Test
    @DisplayName("GET /usuarios/me com token válido retorna os dados sem expor a senha")
    void meComToken() throws Exception {
        String resposta = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "gerente.recife@raizes.example", "senha": "Senha@123"}"""))
                .andReturn().getResponse().getContentAsString();
        String token = JsonPath.read(resposta, "$.accessToken");

        mvc.perform(get("/usuarios/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("gerente.recife@raizes.example"))
                .andExpect(jsonPath("$.perfil").value("GERENTE"))
                .andExpect(jsonPath("$.unidadeId").value(1))
                .andExpect(jsonPath("$.senhaHash").doesNotExist());
    }

    @Test
    @DisplayName("Rota inexistente retorna 404 no formato padrão")
    void rotaInexistente() throws Exception {
        String token = JsonPath.read(mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("""
                        {"email": "admin@raizes.example", "senha": "Senha@123"}"""))
                .andReturn().getResponse().getContentAsString(), "$.accessToken");

        mvc.perform(get("/rota-que-nao-existe").header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("RECURSO_NAO_ENCONTRADO"));
    }
}
