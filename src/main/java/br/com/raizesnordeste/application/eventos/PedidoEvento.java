package br.com.raizesnordeste.application.eventos;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * Evento de domínio publicado no Kafka a cada mudança relevante no pedido.
 * Carrega o estado completo (event-carried state transfer): quem consome não precisa consultar a API.
 */
public record PedidoEvento(String eventoId, String tipo, Long pedidoId, Long unidadeId, String unidade, Long clienteId,
                           String canalPedido, String status, BigDecimal total, List<Item> itens, Instant ocorridoEm) {

    public record Item(String produto, int quantidade) {
    }

    public static final String PEDIDO_CRIADO = "PEDIDO_CRIADO";
    public static final String PEDIDO_PAGO = "PEDIDO_PAGO";
    public static final String PAGAMENTO_RECUSADO = "PAGAMENTO_RECUSADO";
    public static final String PEDIDO_CANCELADO = "PEDIDO_CANCELADO";
}
