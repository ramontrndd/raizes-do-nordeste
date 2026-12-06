package br.com.raizesnordeste.api.cardapio;

import br.com.raizesnordeste.api.cardapio.CardapioDtos.AtualizarItemRequest;
import br.com.raizesnordeste.api.cardapio.CardapioDtos.CardapioResponse;
import br.com.raizesnordeste.api.cardapio.CardapioDtos.IncluirItemRequest;
import br.com.raizesnordeste.api.cardapio.CardapioDtos.ItemCardapioResponse;
import br.com.raizesnordeste.api.comum.ExemplosErro;
import br.com.raizesnordeste.api.erro.ErroResponse;
import br.com.raizesnordeste.application.catalogo.CardapioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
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
import java.time.LocalDate;

@RestController
@RequestMapping("/unidades/{unidadeId}/cardapio")
@RequiredArgsConstructor
@Tag(name = "Cardápio por unidade")
public class CardapioController {

    private static final String GESTOR_DA_UNIDADE = "@escopoUnidade.podeGerenciar(authentication, #unidadeId)";

    private final CardapioService cardapioService;

    @GetMapping
    @SecurityRequirements
    @Operation(summary = "Consulta o cardápio vendável da unidade",
            description = "Retorna só itens ativos, dentro do período sazonal e compatíveis com o tipo de cozinha. "
                    + "O campo disponivel indica se há saldo em estoque.")
    @ApiResponse(responseCode = "200", description = "Cardápio da unidade")
    @ApiResponse(responseCode = "404", description = "Unidade inexistente ou inativa",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.NAO_ENCONTRADO)))
    public CardapioResponse consultar(
            @PathVariable Long unidadeId,
            @Parameter(description = "Data de referência (padrão: hoje)", example = "2027-06-15")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data) {
        return CardapioResponse.de(cardapioService.consultar(unidadeId, data));
    }

    @PostMapping
    @PreAuthorize(GESTOR_DA_UNIDADE)
    @Operation(summary = "Inclui um produto no cardápio da unidade",
            description = "ADMIN ou GERENTE da própria unidade. Cria o registro de estoque zerado, se não existir.")
    @ApiResponse(responseCode = "201", description = "Item incluído")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão ou gerente de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.ACESSO_NEGADO)))
    @ApiResponse(responseCode = "404", description = "Unidade ou produto inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "409", description = "Produto já no cardápio ou exige cozinha completa",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"PRODUTO_INCOMPATIVEL_COM_UNIDADE",
                     "message":"O produto exige cozinha completa e a unidade opera com cozinha reduzida.","details":[],
                     "timestamp":"2026-12-05T12:00:00Z","path":"/unidades/3/cardapio","requestId":"b1c2d3"}""")))
    @ApiResponse(responseCode = "422", description = "Campos inválidos",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.VALIDACAO)))
    public ResponseEntity<ItemCardapioResponse> incluir(@PathVariable Long unidadeId,
                                                        @Valid @RequestBody IncluirItemRequest req) {
        var item = cardapioService.incluir(unidadeId, req.produtoId(), req.preco());
        return ResponseEntity.created(URI.create("/unidades/" + unidadeId + "/cardapio/" + req.produtoId()))
                .body(ItemCardapioResponse.de(item));
    }

    @PutMapping("/{produtoId}")
    @PreAuthorize(GESTOR_DA_UNIDADE)
    @Operation(summary = "Altera preço ou ativa/desativa um item do cardápio", description = "ADMIN ou GERENTE da própria unidade.")
    @ApiResponse(responseCode = "200", description = "Item atualizado")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão ou gerente de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Item inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "422", description = "Campos inválidos",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ItemCardapioResponse atualizar(@PathVariable Long unidadeId, @PathVariable Long produtoId,
                                          @Valid @RequestBody AtualizarItemRequest req) {
        return ItemCardapioResponse.de(cardapioService.atualizar(unidadeId, produtoId, req.preco(), req.ativo()));
    }

    @DeleteMapping("/{produtoId}")
    @PreAuthorize(GESTOR_DA_UNIDADE)
    @Operation(summary = "Retira um produto do cardápio", description = "Exclusão lógica. ADMIN ou GERENTE da própria unidade.")
    @ApiResponse(responseCode = "204", description = "Item retirado")
    @ApiResponse(responseCode = "403", description = "Perfil sem permissão ou gerente de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Item inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public ResponseEntity<Void> remover(@PathVariable Long unidadeId, @PathVariable Long produtoId) {
        cardapioService.remover(unidadeId, produtoId);
        return ResponseEntity.noContent().build();
    }
}
