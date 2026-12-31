package br.com.raizesnordeste.application.eventos;

import br.com.raizesnordeste.domain.model.Pedido;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.UUID;

/**
 * Registra eventos do pedido na tabela outbox, dentro da transação da operação (Transactional Outbox).
 * Não publica direto no Kafka: se o commit falhar, o evento some junto; se o Kafka estiver fora, o evento espera
 * na tabela até o {@code OutboxRelay} conseguir publicar. Assim banco e broker nunca divergem (problema do dual write).
 */
@Service
@RequiredArgsConstructor
public class EventosPedido {

    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrar(String tipo, Pedido pedido) {
        Instant agora = Instant.now(clock);
        PedidoEvento evento = new PedidoEvento(UUID.randomUUID().toString(), tipo, pedido.getId(),
                pedido.getUnidade().getId(), pedido.getUnidade().getNome(), pedido.getClienteId(),
                pedido.getCanalPedido().name(), pedido.getStatus().name(), pedido.getTotal(),
                pedido.getItens().stream()
                        .sorted(Comparator.comparing(i -> i.getProduto().getId()))
                        .map(i -> new PedidoEvento.Item(i.getProduto().getNome(), i.getQuantidade()))
                        .toList(),
                agora);

        jdbc.sql("""
                        INSERT INTO outbox_evento (evento_id, agregado, agregado_id, tipo, payload, criado_em)
                        VALUES (?, 'PEDIDO', ?, ?, CAST(? AS jsonb), ?)""")
                .params(UUID.fromString(evento.eventoId()), pedido.getId().toString(), tipo,
                        objectMapper.writeValueAsString(evento), Timestamp.from(agora))
                .update();
    }
}
