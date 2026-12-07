package br.com.raizesnordeste.api.estoque;

import br.com.raizesnordeste.application.estoque.EstoqueService.NovaMovimentacao;
import br.com.raizesnordeste.application.estoque.EstoqueService.Resultado;
import br.com.raizesnordeste.domain.model.CategoriaProduto;
import br.com.raizesnordeste.domain.model.Estoque;
import br.com.raizesnordeste.domain.model.MovimentacaoEstoque;
import br.com.raizesnordeste.domain.model.TipoMovimentacao;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.OffsetDateTime;

public final class EstoqueDtos {

    private EstoqueDtos() {
    }

    public record SaldoResponse(Long produtoId, String produto, CategoriaProduto categoria, int quantidade,
                                boolean disponivel, OffsetDateTime atualizadoEm) {

        public static SaldoResponse de(Estoque e) {
            return new SaldoResponse(e.getProduto().getId(), e.getProduto().getNome(), e.getProduto().getCategoria(),
                    e.getQuantidade(), e.disponivel(), e.getAtualizadoEm());
        }
    }

    public record MovimentacaoRequest(
            @NotNull @Schema(example = "7") Long produtoId,
            @NotNull @Schema(description = "ENTRADA, SAIDA ou AJUSTE", example = "ENTRADA") TipoMovimentacao tipo,
            @NotNull @PositiveOrZero
            @Schema(description = "Quantidade movimentada. No AJUSTE é o saldo contado no inventário.", example = "20")
            Integer quantidade,
            @NotBlank @Size(max = 255) @Schema(example = "Recebimento do fornecedor") String motivo) {

        public NovaMovimentacao dados() {
            return new NovaMovimentacao(produtoId, tipo, quantidade, motivo.trim());
        }
    }

    public record MovimentacaoResponse(Long id, Long produtoId, String produto, TipoMovimentacao tipo,
                                       @Schema(description = "Positiva para entrada, negativa para saída") int quantidade,
                                       Integer saldoAnterior, Integer saldoAtual, String motivo,
                                       Long usuarioId, Long pedidoId, OffsetDateTime criadoEm) {

        public static MovimentacaoResponse de(MovimentacaoEstoque m) {
            return de(m, null, null);
        }

        public static MovimentacaoResponse de(Resultado r) {
            return de(r.movimentacao(), r.saldoAnterior(), r.saldoAtual());
        }

        private static MovimentacaoResponse de(MovimentacaoEstoque m, Integer anterior, Integer atual) {
            return new MovimentacaoResponse(m.getId(), m.getEstoque().getProduto().getId(),
                    m.getEstoque().getProduto().getNome(), m.getTipo(), m.getQuantidade(), anterior, atual,
                    m.getMotivo(), m.getUsuarioId(), m.getPedidoId(), m.getCriadoEm());
        }
    }
}
