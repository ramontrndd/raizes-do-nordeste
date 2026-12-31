package br.com.raizesnordeste.infrastructure.mensageria;

import br.com.raizesnordeste.application.eventos.PedidoEvento;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.listener.ConsumerSeekAware;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;

/**
 * Consumer group "painel-cozinha". Ao iniciar, volta ao começo do tópico e reconstrói o painel lendo todo o histórico:
 * o Kafka guarda os eventos (retenção), então a projeção pode ser refeita a qualquer momento (replay).
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.mensageria.habilitada", havingValue = "true")
public class PainelCozinhaConsumer implements ConsumerSeekAware {

    private final PainelTempoReal painel;
    private final ObjectMapper objectMapper;

    @Override
    public void onPartitionsAssigned(Map<TopicPartition, Long> atribuicoes, ConsumerSeekCallback callback) {
        callback.seekToBeginning(atribuicoes.keySet());
    }

    @KafkaListener(id = "painel-cozinha", topics = "${app.mensageria.topico-pedidos}", groupId = "painel-cozinha")
    public void consumir(String json,
                         @Header(KafkaHeaders.RECEIVED_PARTITION) int particao,
                         @Header(KafkaHeaders.OFFSET) long offset) {
        PedidoEvento evento = objectMapper.readValue(json, PedidoEvento.class);
        painel.registrar("kafka", "%s pedido #%d (partição %d, offset %d)"
                .formatted(evento.tipo(), evento.pedidoId(), particao, offset));
        painel.aplicar(evento);
    }
}
