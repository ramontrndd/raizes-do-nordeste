package br.com.raizesnordeste;

import com.jayway.jsonpath.JsonPath;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

/** Faz login com um usuário do seed e devolve o header Authorization. */
public final class TokenTeste {

    private TokenTeste() {
    }

    public static String bearer(MockMvc mvc, String email) throws Exception {
        String corpo = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"senha\":\"Senha@123\"}"))
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(corpo, "$.accessToken");
    }
}
