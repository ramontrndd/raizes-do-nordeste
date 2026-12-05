package br.com.raizesnordeste.infrastructure.security;

import br.com.raizesnordeste.api.erro.ErroResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Respostas 401/403 geradas pelo Spring Security, no formato padrão de erro. */
@Component
@RequiredArgsConstructor
public class RespostaErroSeguranca implements AuthenticationEntryPoint, AccessDeniedHandler {

    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest req, HttpServletResponse res, AuthenticationException ex) throws IOException {
        if (ex instanceof InvalidBearerTokenException) {
            escrever(res, HttpStatus.UNAUTHORIZED, ErroResponse.of("TOKEN_INVALIDO",
                    "Token inválido ou expirado.", null, req.getRequestURI()));
        } else {
            escrever(res, HttpStatus.UNAUTHORIZED, ErroResponse.of("NAO_AUTENTICADO",
                    "Autenticação necessária. Envie o header Authorization: Bearer <token>.", null, req.getRequestURI()));
        }
    }

    @Override
    public void handle(HttpServletRequest req, HttpServletResponse res, AccessDeniedException ex) throws IOException {
        escrever(res, HttpStatus.FORBIDDEN, ErroResponse.of("ACESSO_NEGADO",
                "Seu perfil não tem permissão para esta operação.", null, req.getRequestURI()));
    }

    private void escrever(HttpServletResponse res, HttpStatus status, ErroResponse corpo) throws IOException {
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(res.getOutputStream(), corpo);
    }
}
