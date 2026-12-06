package br.com.raizesnordeste.api.cardapio;

import br.com.raizesnordeste.application.catalogo.CardapioService.Cardapio;
import br.com.raizesnordeste.application.catalogo.CardapioService.ItemCardapio;
import br.com.raizesnordeste.domain.model.CategoriaProduto;
import br.com.raizesnordeste.domain.model.Produto;
import br.com.raizesnordeste.domain.model.TipoCozinha;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public final class CardapioDtos {

    private CardapioDtos() {
    }

    public record IncluirItemRequest(
            @NotNull @Schema(example = "4") Long produtoId,
            @NotNull @DecimalMin(value = "0.01", message = "Deve ser maior que zero")
            @Digits(integer = 8, fraction = 2) @Schema(example = "15.90") BigDecimal preco) {
    }

    public record AtualizarItemRequest(
            @NotNull @DecimalMin(value = "0.01", message = "Deve ser maior que zero")
            @Digits(integer = 8, fraction = 2) @Schema(example = "15.90") BigDecimal preco,
            @NotNull @Schema(example = "true") Boolean ativo) {
    }

    public record ItemCardapioResponse(Long produtoId, String nome, String descricao, CategoriaProduto categoria,
                                       BigDecimal preco, boolean ativo,
                                       @Schema(description = "Há saldo em estoque na unidade") boolean disponivel,
                                       LocalDate disponivelAte) {

        public static ItemCardapioResponse de(ItemCardapio i) {
            Produto p = i.item().getProduto();
            return new ItemCardapioResponse(p.getId(), p.getNome(), p.getDescricao(), p.getCategoria(),
                    i.item().getPreco(), i.item().isAtivo(), i.quantidadeEstoque() > 0, p.getDisponivelAte());
        }
    }

    public record CardapioResponse(Long unidadeId, String unidade, TipoCozinha tipoCozinha, LocalDate data,
                                   List<ItemCardapioResponse> itens) {

        public static CardapioResponse de(Cardapio c) {
            return new CardapioResponse(c.unidade().getId(), c.unidade().getNome(), c.unidade().getTipoCozinha(),
                    c.data(), c.itens().stream().map(ItemCardapioResponse::de).toList());
        }
    }
}
