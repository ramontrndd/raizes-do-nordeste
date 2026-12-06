package br.com.raizesnordeste.api.unidade;

import br.com.raizesnordeste.api.comum.ExemplosErro;
import br.com.raizesnordeste.api.comum.PaginaResponse;
import br.com.raizesnordeste.api.comum.Paginacao;
import br.com.raizesnordeste.api.erro.ErroResponse;
import br.com.raizesnordeste.api.unidade.UnidadeDtos.UnidadeRequest;
import br.com.raizesnordeste.api.unidade.UnidadeDtos.UnidadeResponse;
import br.com.raizesnordeste.application.catalogo.UnidadeService;
import br.com.raizesnordeste.domain.model.Unidade;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/unidades")
@RequiredArgsConstructor
@Tag(name = "Unidades")
public class UnidadeController {

    private final UnidadeService unidadeService;

    @GetMapping
    @SecurityRequirements
    @Operation(summary = "Lista as unidades ativas (paginado)")
    @ApiResponse(responseCode = "200", description = "Página de unidades")
    @ApiResponse(responseCode = "422", description = "page ou limit fora do intervalo",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.PAGINACAO_INVALIDA)))
    public PaginaResponse<UnidadeResponse> listar(@RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "20") int limit) {
        return PaginaResponse.de(unidadeService.listarAtivas(Paginacao.de(page, limit, Sort.by("nome"))),
                UnidadeResponse::de);
    }

    @GetMapping("/{id}")
    @SecurityRequirements
    @Operation(summary = "Detalha uma unidade")
    @ApiResponse(responseCode = "200", description = "Unidade encontrada")
    @ApiResponse(responseCode = "404", description = "Unidade inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.NAO_ENCONTRADO)))
    public UnidadeResponse buscar(@PathVariable Long id) {
        return UnidadeResponse.de(unidadeService.buscar(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cadastra uma unidade", description = "Somente ADMIN (matriz).")
    @ApiResponse(responseCode = "201", description = "Unidade criada")
    @ApiResponse(responseCode = "401", description = "Sem token",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.NAO_AUTENTICADO)))
    @ApiResponse(responseCode = "403", description = "Perfil diferente de ADMIN",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.ACESSO_NEGADO)))
    @ApiResponse(responseCode = "422", description = "Campos inválidos",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ResponseEntity<UnidadeResponse> criar(@Valid @RequestBody UnidadeRequest req) {
        Unidade unidade = unidadeService.criar(req.dados());
        return ResponseEntity.created(URI.create("/unidades/" + unidade.getId())).body(UnidadeResponse.de(unidade));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Atualiza uma unidade", description = "Somente ADMIN.")
    @ApiResponse(responseCode = "200", description = "Unidade atualizada")
    @ApiResponse(responseCode = "403", description = "Perfil diferente de ADMIN",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Unidade inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "422", description = "Campos inválidos",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public UnidadeResponse atualizar(@PathVariable Long id, @Valid @RequestBody UnidadeRequest req) {
        return UnidadeResponse.de(unidadeService.atualizar(id, req.dados()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Desativa uma unidade", description = "Exclusão lógica, preserva o histórico de pedidos.")
    @ApiResponse(responseCode = "204", description = "Unidade desativada")
    @ApiResponse(responseCode = "403", description = "Perfil diferente de ADMIN",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Unidade inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ResponseEntity<Void> desativar(@PathVariable Long id) {
        unidadeService.desativar(id);
        return ResponseEntity.noContent().build();
    }
}
