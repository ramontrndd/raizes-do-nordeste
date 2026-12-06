package br.com.raizesnordeste.api.produto;

import br.com.raizesnordeste.application.catalogo.ProdutoService.DadosProduto;
import br.com.raizesnordeste.domain.model.CategoriaProduto;
import br.com.raizesnordeste.domain.model.Produto;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public final class ProdutoDtos {

    private ProdutoDtos() {
    }

    public record ProdutoRequest(
            @NotBlank @Size(max = 120) @Schema(example = "Pamonha Doce") String nome,
            @Size(max = 500) @Schema(example = "Pamonha de milho verde com coco") String descricao,
            @NotNull CategoriaProduto categoria,
            @NotNull @Schema(example = "false") Boolean exigeCozinhaCompleta,
            @Schema(description = "Início da venda sazonal (opcional)", example = "2027-06-01") LocalDate disponivelDe,
            @Schema(description = "Fim da venda sazonal (opcional)", example = "2027-07-31") LocalDate disponivelAte) {

        public DadosProduto dados() {
            return new DadosProduto(nome, descricao, categoria, exigeCozinhaCompleta, disponivelDe, disponivelAte);
        }
    }

    public record ProdutoResponse(Long id, String nome, String descricao, CategoriaProduto categoria,
                                  boolean exigeCozinhaCompleta, LocalDate disponivelDe, LocalDate disponivelAte,
                                  boolean ativo) {

        public static ProdutoResponse de(Produto p) {
            return new ProdutoResponse(p.getId(), p.getNome(), p.getDescricao(), p.getCategoria(),
                    p.isExigeCozinhaCompleta(), p.getDisponivelDe(), p.getDisponivelAte(), p.isAtivo());
        }
    }
}
