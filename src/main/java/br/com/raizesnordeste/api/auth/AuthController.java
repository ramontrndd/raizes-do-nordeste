package br.com.raizesnordeste.api.auth;

import br.com.raizesnordeste.api.auth.AuthDtos.LoginRequest;
import br.com.raizesnordeste.api.auth.AuthDtos.LoginResponse;
import br.com.raizesnordeste.api.auth.AuthDtos.UsuarioResumo;
import br.com.raizesnordeste.api.erro.ErroResponse;
import br.com.raizesnordeste.application.auth.AutenticacaoService;
import br.com.raizesnordeste.application.auth.AutenticacaoService.Autenticacao;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Tag(name = "Autenticação")
public class AuthController {

    private final AutenticacaoService autenticacaoService;

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Autentica o usuário e retorna o token JWT")
    @ApiResponse(responseCode = "200", description = "Autenticado")
    @ApiResponse(responseCode = "401", description = "E-mail ou senha inválidos",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"CREDENCIAIS_INVALIDAS","message":"E-mail ou senha inválidos.","details":[],
                     "timestamp":"2026-12-05T12:00:00Z","path":"/auth/login"}""")))
    @ApiResponse(responseCode = "422", description = "Campos inválidos",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        Autenticacao auth = autenticacaoService.autenticar(request.email(), request.senha());
        var usuario = auth.usuario();
        return new LoginResponse(auth.token().token(), "Bearer", auth.token().expiraEmSegundos(),
                new UsuarioResumo(usuario.getId(), usuario.getNome(), usuario.getPerfil()));
    }
}
