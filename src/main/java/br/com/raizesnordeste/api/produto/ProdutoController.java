package br.com.raizesnordeste.api.produto;

import br.com.raizesnordeste.api.comum.ExemplosErro;
import br.com.raizesnordeste.api.comum.PaginaResponse;
import br.com.raizesnordeste.api.comum.Paginacao;
import br.com.raizesnordeste.api.erro.ErroResponse;
import br.com.raizesnordeste.api.produto.ProdutoDtos.ProdutoRequest;
import br.com.raizesnordeste.api.produto.ProdutoDtos.ProdutoResponse;
import br.com.raizesnordeste.application.catalogo.ProdutoService;
import br.com.raizesnordeste.domain.model.CategoriaProduto;
import br.com.raizesnordeste.domain.model.Produto;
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
@RequestMapping("/produtos")
@RequiredArgsConstructor
@Tag(name = "Produtos")
public class ProdutoController {

    private final ProdutoService produtoService;

    @GetMapping
    @SecurityRequirements
    @Operation(summary = "Lista o catálogo da rede (paginado)", description = "Filtro opcional por categoria.")
    @ApiResponse(responseCode = "200", description = "Página de produtos")
    @ApiResponse(responseCode = "422", description = "page ou limit fora do intervalo",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.PAGINACAO_INVALIDA)))
    public PaginaResponse<ProdutoResponse> listar(@RequestParam(required = false) CategoriaProduto categoria,
                                                  @RequestParam(defaultValue = "1") int page,
                                                  @RequestParam(defaultValue = "20") int limit) {
        return PaginaResponse.de(produtoService.listarAtivos(categoria, Paginacao.de(page, limit, Sort.by("nome"))),
                ProdutoResponse::de);
    }

    @GetMapping("/{id}")
    @SecurityRequirements
    @Operation(summary = "Detalha um produto")
    @ApiResponse(responseCode = "200", description = "Produto encontrado")
    @ApiResponse(responseCode = "404", description = "Produto inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ProdutoResponse buscar(@PathVariable Long id) {
        return ProdutoResponse.de(produtoService.buscar(id));
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Cadastra um produto no catálogo", description = "Somente ADMIN. O preço é definido no cardápio de cada unidade.")
    @ApiResponse(responseCode = "201", description = "Produto criado")
    @ApiResponse(responseCode = "401", description = "Sem token",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.NAO_AUTENTICADO)))
    @ApiResponse(responseCode = "403", description = "Perfil diferente de ADMIN",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.ACESSO_NEGADO)))
    @ApiResponse(responseCode = "409", description = "Nome já cadastrado",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "422", description = "Campos inválidos",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ResponseEntity<ProdutoResponse> criar(@Valid @RequestBody ProdutoRequest req) {
        Produto produto = produtoService.criar(req.dados());
        return ResponseEntity.created(URI.create("/produtos/" + produto.getId())).body(ProdutoResponse.de(produto));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Atualiza um produto", description = "Somente ADMIN.")
    @ApiResponse(responseCode = "200", description = "Produto atualizado")
    @ApiResponse(responseCode = "403", description = "Perfil diferente de ADMIN",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Produto inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "409", description = "Nome já cadastrado",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ProdutoResponse atualizar(@PathVariable Long id, @Valid @RequestBody ProdutoRequest req) {
        return ProdutoResponse.de(produtoService.atualizar(id, req.dados()));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Desativa um produto", description = "Exclusão lógica. O produto deixa de aparecer nos cardápios.")
    @ApiResponse(responseCode = "204", description = "Produto desativado")
    @ApiResponse(responseCode = "403", description = "Perfil diferente de ADMIN",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Produto inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ResponseEntity<Void> desativar(@PathVariable Long id) {
        produtoService.desativar(id);
        return ResponseEntity.noContent().build();
    }
}
