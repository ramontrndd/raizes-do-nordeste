package br.com.raizesnordeste.infrastructure.mensageria;

import br.com.raizesnordeste.application.eventos.PedidoEvento;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

/**
 * Ponte Kafka → RabbitMQ (consumer group "notificacoes").
 * Lê os fatos do Kafka e decide quais viram trabalho: uma notificação por canal, roteada pelo topic exchange.
 * O canal de entrega depende de onde o pedido foi feito: APP recebe push, WEB e PICKUP recebem e-mail,
 * TOTEM e BALCAO chamam a senha no painel da loja.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.mensageria.habilitada", havingValue = "true")
public class NotificacaoRoteador {

    private final RabbitTemplate rabbit;
    private final ObjectMapper objectMapper;
    private final PainelTempoReal painel;

    @KafkaListener(id = "notificacoes", topics = "${app.mensageria.topico-pedidos}", groupId = "notificacoes")
    public void rotear(String json) {
        PedidoEvento e = objectMapper.readValue(json, PedidoEvento.class);
        String mensagem = switch (e.tipo()) {
            case PedidoEvento.PEDIDO_PAGO -> "Pagamento confirmado! Seu pedido #%d (R$ %s) já foi para a cozinha."
                    .formatted(e.pedidoId(), e.total());
            case PedidoEvento.PAGAMENTO_RECUSADO -> "Pagamento do pedido #%d recusado. Tente outra forma de pagamento."
                    .formatted(e.pedidoId());
            case "PEDIDO_PRONTO" -> "Pedido #%d pronto! Pode retirar no balcão da %s.".formatted(e.pedidoId(), e.unidade());
            case PedidoEvento.PEDIDO_CANCELADO -> "Pedido #%d cancelado.".formatted(e.pedidoId());
            default -> null; // os demais eventos não geram notificação
        };
        if (mensagem == null) {
            return;
        }

        String canal = switch (e.canalPedido()) {
            case "APP" -> "push";
            case "WEB", "PICKUP" -> "email";
            default -> "painel";
        };
        // O id do evento identifica a notificação: reentregas do Kafka geram o mesmo id e o worker descarta a repetida
        Notificacao notificacao = new Notificacao(e.eventoId(), e.pedidoId(), e.clienteId(), canal, mensagem);
        rabbit.convertAndSend(MensageriaConfig.EXCHANGE_NOTIFICACOES, "notificacao." + canal,
                objectMapper.writeValueAsString(notificacao), m -> {
                    m.getMessageProperties().setMessageId(notificacao.id());
                    m.getMessageProperties().setContentType(MessageProperties.CONTENT_TYPE_JSON);
                    return m;
                });
        painel.registrar("kafka→rabbit", "%s do pedido #%d virou notificação (routing key notificacao.%s)"
                .formatted(e.tipo(), e.pedidoId(), canal));
    }
}
