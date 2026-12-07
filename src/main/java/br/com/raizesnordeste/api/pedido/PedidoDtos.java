package br.com.raizesnordeste.api.pedido;

import br.com.raizesnordeste.application.pedido.PedidoService.ItemSolicitado;
import br.com.raizesnordeste.application.pedido.PedidoService.NovoPedido;
import br.com.raizesnordeste.domain.model.CanalPedido;
import br.com.raizesnordeste.domain.model.FormaPagamento;
import br.com.raizesnordeste.domain.model.ItemPedido;
import br.com.raizesnordeste.domain.model.Pedido;
import br.com.raizesnordeste.domain.model.PedidoStatusHistorico;
import br.com.raizesnordeste.domain.model.StatusPedido;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

public final class PedidoDtos {

    private PedidoDtos() {
    }

    public record ItemRequest(
            @NotNull @Schema(example = "1") Long produtoId,
            @NotNull @Min(1) @Max(50) @Schema(example = "2") Integer quantidade) {
    }

    public record CriarPedidoRequest(
            @NotNull @Schema(example = "1") Long unidadeId,
            @NotNull @Schema(description = "Canal de origem do pedido", example = "APP") CanalPedido canalPedido,
            @NotNull @Schema(example = "PIX") FormaPagamento formaPagamento,
            @Schema(description = "Usado pelo atendente para identificar o cliente. Ignorado quando o próprio cliente faz o pedido.")
            Long clienteId,
            @NotEmpty @Size(max = 30) @Valid List<ItemRequest> itens,
            @PositiveOrZero
            @Schema(description = "Opcional. Pontos de fidelidade a resgatar (múltiplos de 100; 100 pontos = R$ 5,00; até 50% do pedido)",
                    example = "100")
            Integer pontosResgatar) {

        public NovoPedido dados() {
            return new NovoPedido(unidadeId, clienteId, canalPedido, formaPagamento,
                    itens.stream().map(i -> new ItemSolicitado(i.produtoId(), i.quantidade())).toList(), pontosResgatar);
        }
    }

    public record CancelarPedidoRequest(
            @NotBlank @Size(max = 255) @Schema(example = "Cliente desistiu da compra") String motivo) {
    }

    public record AlterarStatusRequest(
            @NotNull @Schema(description = "EM_PREPARO, PRONTO ou ENTREGUE", example = "EM_PREPARO") StatusPedido status) {
    }

    public record ItemResponse(Long produtoId, String produto, int quantidade, BigDecimal precoUnitario, BigDecimal subtotal) {

        static ItemResponse de(ItemPedido i) {
            return new ItemResponse(i.getProduto().getId(), i.getProduto().getNome(), i.getQuantidade(),
                    i.getPrecoUnitario(), i.getSubtotal());
        }
    }

    public record HistoricoResponse(StatusPedido statusAnterior, StatusPedido statusNovo, Long usuarioId,
                                    OffsetDateTime criadoEm) {

        static HistoricoResponse de(PedidoStatusHistorico h) {
            return new HistoricoResponse(h.getStatusAnterior(), h.getStatusNovo(), h.getUsuarioId(), h.getCriadoEm());
        }
    }

    public record PedidoResponse(Long id, Long unidadeId, String unidade, Long clienteId, CanalPedido canalPedido,
                                 StatusPedido status, FormaPagamento formaPagamento, BigDecimal subtotal,
                                 BigDecimal desconto, int pontosResgatados, BigDecimal total, String motivoCancelamento,
                                 List<ItemResponse> itens, List<HistoricoResponse> historico,
                                 OffsetDateTime criadoEm) {

        public static PedidoResponse de(Pedido p) {
            return new PedidoResponse(p.getId(), p.getUnidade().getId(), p.getUnidade().getNome(), p.getClienteId(),
                    p.getCanalPedido(), p.getStatus(), p.getFormaPagamento(), p.getSubtotal(), p.getDesconto(),
                    p.getPontosResgatados(), p.getTotal(), p.getMotivoCancelamento(),
                    p.getItens().stream().map(ItemResponse::de).toList(),
                    p.getHistorico().stream().map(HistoricoResponse::de).toList(),
                    p.getCriadoEm());
        }
    }

    public record PedidoResumoResponse(Long id, Long unidadeId, Long clienteId, CanalPedido canalPedido,
                                       StatusPedido status, BigDecimal total, OffsetDateTime criadoEm) {

        public static PedidoResumoResponse de(Pedido p) {
            return new PedidoResumoResponse(p.getId(), p.getUnidade().getId(), p.getClienteId(), p.getCanalPedido(),
                    p.getStatus(), p.getTotal(), p.getCriadoEm());
        }
    }
}
