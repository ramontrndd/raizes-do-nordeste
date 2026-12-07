package br.com.raizesnordeste.api.usuario;

import br.com.raizesnordeste.api.erro.ErroResponse;
import br.com.raizesnordeste.api.usuario.UsuarioDtos.CadastroClienteRequest;
import br.com.raizesnordeste.api.usuario.UsuarioDtos.ConsentimentoRequest;
import br.com.raizesnordeste.api.usuario.UsuarioDtos.ConsentimentoResponse;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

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

    @GetMapping("/me/consentimentos")
    @Operation(summary = "Histórico de consentimentos do usuário logado (mais recente primeiro)")
    @ApiResponse(responseCode = "200", description = "Concessões e revogações com versão do termo e data")
    public List<ConsentimentoResponse> consentimentos(@AuthenticationPrincipal Jwt jwt) {
        return usuarioService.consentimentos(UsuarioAutenticado.de(jwt).id()).stream()
                .map(ConsentimentoResponse::de).toList();
    }

    @PostMapping("/me/consentimentos")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Concede ou revoga um consentimento",
            description = "Cada decisão gera um novo registro (data, versão do termo e IP). Revogar FIDELIDADE interrompe "
                    + "o acúmulo e o resgate de pontos e apaga a data de nascimento.")
    @ApiResponse(responseCode = "201", description = "Decisão registrada")
    @ApiResponse(responseCode = "422", description = "Finalidade inválida ou campo ausente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ConsentimentoResponse registrarConsentimento(@Valid @RequestBody ConsentimentoRequest req,
                                                        @AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        return ConsentimentoResponse.de(usuarioService.registrarConsentimento(UsuarioAutenticado.de(jwt).id(),
                req.finalidade(), req.concedido(), http.getRemoteAddr()));
    }

    @DeleteMapping("/me")
    @PreAuthorize("hasRole('CLIENTE')")
    @Operation(summary = "Exclui a própria conta (anonimização LGPD)",
            description = "Remove nome, e-mail, telefone e data de nascimento, revoga os consentimentos e bloqueia o login. "
                    + "Pedidos e pagamentos são mantidos sem identificação, por obrigação legal.")
    @ApiResponse(responseCode = "204", description = "Conta anonimizada")
    @ApiResponse(responseCode = "403", description = "Perfil diferente de CLIENTE",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ResponseEntity<Void> excluirConta(@AuthenticationPrincipal Jwt jwt) {
        Long id = UsuarioAutenticado.de(jwt).id();
        usuarioService.anonimizar(id, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Consulta os dados pessoais de um usuário", description = "Somente ADMIN. Todo acesso é registrado na auditoria.")
    @ApiResponse(responseCode = "200", description = "Dados do usuário")
    @ApiResponse(responseCode = "403", description = "Perfil diferente de ADMIN",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Usuário inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public UsuarioResponse consultar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        Usuario usuario = usuarioService.consultarDadosPessoais(id, UsuarioAutenticado.de(jwt).id());
        return UsuarioResponse.de(usuario, usuarioService.possuiConsentimento(id, FinalidadeConsentimento.FIDELIDADE));
    }

    @PostMapping("/{id}/anonimizacao")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Anonimiza um cliente a pedido do titular (LGPD)", description = "Somente ADMIN. Registrado na auditoria.")
    @ApiResponse(responseCode = "204", description = "Cliente anonimizado")
    @ApiResponse(responseCode = "404", description = "Usuário inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "409", description = "Usuário não é cliente ou já foi anonimizado",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ResponseEntity<Void> anonimizar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        usuarioService.anonimizar(id, UsuarioAutenticado.de(jwt).id());
        return ResponseEntity.noContent().build();
    }
}
