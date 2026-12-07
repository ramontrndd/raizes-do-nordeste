package br.com.raizesnordeste.api.estoque;

import br.com.raizesnordeste.api.comum.ExemplosErro;
import br.com.raizesnordeste.api.comum.PaginaResponse;
import br.com.raizesnordeste.api.comum.Paginacao;
import br.com.raizesnordeste.api.erro.ErroResponse;
import br.com.raizesnordeste.api.estoque.EstoqueDtos.MovimentacaoRequest;
import br.com.raizesnordeste.api.estoque.EstoqueDtos.MovimentacaoResponse;
import br.com.raizesnordeste.api.estoque.EstoqueDtos.SaldoResponse;
import br.com.raizesnordeste.application.estoque.EstoqueService;
import br.com.raizesnordeste.infrastructure.security.UsuarioAutenticado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/unidades/{unidadeId}/estoque")
@RequiredArgsConstructor
@Tag(name = "Estoque por unidade")
public class EstoqueController {

    private final EstoqueService estoqueService;

    @GetMapping
    @PreAuthorize("@escopoUnidade.pertence(authentication, #unidadeId)")
    @Operation(summary = "Consulta o saldo de estoque da unidade (paginado)",
            description = "ADMIN ou funcionário da própria unidade.")
    @ApiResponse(responseCode = "200", description = "Saldos por produto")
    @ApiResponse(responseCode = "401", description = "Sem token",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.NAO_AUTENTICADO)))
    @ApiResponse(responseCode = "403", description = "Cliente ou funcionário de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.ACESSO_NEGADO)))
    @ApiResponse(responseCode = "404", description = "Unidade inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public PaginaResponse<SaldoResponse> listar(@PathVariable Long unidadeId,
                                                @RequestParam(defaultValue = "1") int page,
                                                @RequestParam(defaultValue = "20") int limit) {
        return PaginaResponse.de(estoqueService.listar(unidadeId, Paginacao.de(page, limit, Sort.unsorted())),
                SaldoResponse::de);
    }

    @PostMapping("/movimentacoes")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("@escopoUnidade.podeGerenciar(authentication, #unidadeId)")
    @Operation(summary = "Lança entrada, saída ou ajuste de inventário",
            description = "ADMIN ou GERENTE da própria unidade. Toda movimentação é registrada na auditoria.")
    @ApiResponse(responseCode = "201", description = "Movimentação registrada, com saldo anterior e atual")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão ou gerente de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.ACESSO_NEGADO)))
    @ApiResponse(responseCode = "404", description = "Produto sem estoque cadastrado na unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "409", description = "Saída maior que o saldo",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"ESTOQUE_INSUFICIENTE","message":"Estoque insuficiente para Bolo de Macaxeira. Disponível: 2.",
                     "details":[],"timestamp":"2026-12-07T12:00:00Z","path":"/unidades/1/estoque/movimentacoes",
                     "requestId":"b1c2d3"}""")))
    @ApiResponse(responseCode = "422", description = "Tipo não permitido, quantidade inválida ou motivo ausente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public MovimentacaoResponse movimentar(@PathVariable Long unidadeId, @Valid @RequestBody MovimentacaoRequest req,
                                           @AuthenticationPrincipal Jwt jwt) {
        Long usuarioId = UsuarioAutenticado.de(jwt).id();
        return MovimentacaoResponse.de(estoqueService.movimentar(unidadeId, req.dados(), usuarioId));
    }

    @GetMapping("/movimentacoes")
    @PreAuthorize("@escopoUnidade.podeGerenciar(authentication, #unidadeId)")
    @Operation(summary = "Histórico de movimentações (paginado, mais recentes primeiro)",
            description = "ADMIN ou GERENTE da própria unidade. Filtro opcional por produto.")
    @ApiResponse(responseCode = "200", description = "Página de movimentações")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão ou gerente de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public PaginaResponse<MovimentacaoResponse> historico(@PathVariable Long unidadeId,
                                                          @RequestParam(required = false) Long produtoId,
                                                          @RequestParam(defaultValue = "1") int page,
                                                          @RequestParam(defaultValue = "20") int limit) {
        return PaginaResponse.de(estoqueService.historico(unidadeId, produtoId, Paginacao.de(page, limit, Sort.unsorted())),
                MovimentacaoResponse::de);
    }
}
