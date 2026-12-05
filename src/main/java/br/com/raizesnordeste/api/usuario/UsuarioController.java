package br.com.raizesnordeste.api.usuario;

import br.com.raizesnordeste.api.erro.ErroResponse;
import br.com.raizesnordeste.api.usuario.UsuarioDtos.CadastroClienteRequest;
import br.com.raizesnordeste.api.usuario.UsuarioDtos.UsuarioResponse;
import br.com.raizesnordeste.application.usuario.UsuarioService;
import br.com.raizesnordeste.application.usuario.UsuarioService.NovoCliente;
import br.com.raizesnordeste.domain.model.FinalidadeConsentimento;
import br.com.raizesnordeste.domain.model.Usuario;
import br.com.raizesnordeste.infrastructure.security.UsuarioAutenticado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/usuarios")
@RequiredArgsConstructor
@Tag(name = "Usuários")
public class UsuarioController {

    private final UsuarioService usuarioService;

    @PostMapping
    @SecurityRequirements
    @Operation(summary = "Cadastra um cliente", description = "Cadastro público. O consentimento de fidelidade é registrado com data, versão do termo e IP.")
    @ApiResponse(responseCode = "201", description = "Cliente cadastrado")
    @ApiResponse(responseCode = "409", description = "E-mail já cadastrado",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"EMAIL_JA_CADASTRADO","message":"Já existe um usuário com este e-mail.","details":[],
                     "timestamp":"2026-12-05T12:00:00Z","path":"/usuarios"}""")))
    @ApiResponse(responseCode = "422", description = "Campos inválidos",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"VALIDACAO","message":"Um ou mais campos são inválidos.",
                     "details":[{"field":"email","issue":"E-mail inválido"}],
                     "timestamp":"2026-12-05T12:00:00Z","path":"/usuarios"}""")))
    public ResponseEntity<UsuarioResponse> cadastrar(@Valid @RequestBody CadastroClienteRequest req, HttpServletRequest http) {
        Usuario usuario = usuarioService.cadastrarCliente(new NovoCliente(req.nome(), req.email(), req.senha(),
                req.telefone(), req.dataNascimento(), req.consentiuFidelidade(), http.getRemoteAddr()));
        return ResponseEntity.created(URI.create("/usuarios/me"))
                .body(UsuarioResponse.de(usuario, req.consentiuFidelidade()));
    }

    @GetMapping("/me")
    @Operation(summary = "Retorna os dados do usuário autenticado")
    @ApiResponse(responseCode = "200", description = "Dados do usuário")
    @ApiResponse(responseCode = "401", description = "Token ausente, inválido ou expirado",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public UsuarioResponse me(@AuthenticationPrincipal Jwt jwt) {
        Long id = UsuarioAutenticado.de(jwt).id();
        Usuario usuario = usuarioService.buscar(id);
        return UsuarioResponse.de(usuario, usuarioService.possuiConsentimento(id, FinalidadeConsentimento.FIDELIDADE));
    }
}
