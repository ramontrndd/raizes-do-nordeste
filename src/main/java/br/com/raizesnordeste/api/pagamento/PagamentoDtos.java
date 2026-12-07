package br.com.raizesnordeste.api.pagamento;

import br.com.raizesnordeste.application.pagamento.GatewayPagamento.Simulacao;
import br.com.raizesnordeste.domain.model.FormaPagamento;
import br.com.raizesnordeste.domain.model.Pagamento;
import br.com.raizesnordeste.domain.model.StatusPagamento;
import br.com.raizesnordeste.domain.model.StatusPedido;
import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

public final class PagamentoDtos {

    private PagamentoDtos() {
    }

    public record PagamentoRequest(
            @Schema(description = "Somente no gateway mock: APROVAR (padrão), RECUSAR ou TIMEOUT", example = "APROVAR")
            Simulacao simulacao) {
    }

    public record PagamentoResponse(Long id, Long pedidoId, StatusPagamento status, StatusPedido statusPedido,
                                    FormaPagamento formaPagamento, BigDecimal valor, String transacaoExternaId,
                                    String mensagem, String idempotencyKey, OffsetDateTime criadoEm) {

        public static PagamentoResponse de(Pagamento p) {
            return new PagamentoResponse(p.getId(), p.getPedido().getId(), p.getStatus(), p.getPedido().getStatus(),
                    p.getFormaPagamento(), p.getValor(), p.getTransacaoExternaId(), p.getMensagem(),
                    p.getIdempotencyKey(), p.getCriadoEm());
        }
    }
}
