package br.com.raizesnordeste.api.auth;

import br.com.raizesnordeste.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class AuthControllerTest {

    @Autowired
    private MockMvc mvc;

    @Test
    @DisplayName("Login válido retorna token JWT e dados resumidos do usuário")
    void loginValido() throws Exception {
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "maria@cliente.example", "senha": "Senha@123"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", not(emptyString())))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.usuario.perfil").value("CLIENTE"))
                .andExpect(jsonPath("$.usuario.senhaHash").doesNotExist());
    }

    @Test
    @DisplayName("E-mail é comparado sem diferenciar maiúsculas")
    void loginEmailMaiusculo() throws Exception {
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "ADMIN@raizes.example", "senha": "Senha@123"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usuario.perfil").value("ADMIN"));
    }

    @Test
    @DisplayName("Senha errada retorna 401 CREDENCIAIS_INVALIDAS no formato padrão")
    void senhaErrada() throws Exception {
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "maria@cliente.example", "senha": "errada123"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.error").value("CREDENCIAIS_INVALIDAS"))
                .andExpect(jsonPath("$.message").value("E-mail ou senha inválidos."))
                .andExpect(jsonPath("$.details").isArray())
                .andExpect(jsonPath("$.timestamp").exists())
                .andExpect(jsonPath("$.path").value("/auth/login"))
                .andExpect(jsonPath("$.requestId").exists());
    }

    @Test
    @DisplayName("E-mail inexistente retorna a mesma mensagem de senha errada")
    void emailInexistente() throws Exception {
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "ninguem@cliente.example", "senha": "Senha@123"}"""))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("CREDENCIAIS_INVALIDAS"));
    }

    @Test
    @DisplayName("Campo obrigatório ausente retorna 422 com o campo nos detalhes")
    void campoAusente() throws Exception {
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "maria@cliente.example"}"""))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.error").value("VALIDACAO"))
                .andExpect(jsonPath("$.details[0].field").value("senha"))
                .andExpect(jsonPath("$.details[0].issue").value("Obrigatório"));
    }

    @Test
    @DisplayName("JSON malformado retorna 400 REQUISICAO_INVALIDA")
    void jsonMalformado() throws Exception {
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"email\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("REQUISICAO_INVALIDA"));
    }
}
