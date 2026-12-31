package br.com.raizesnordeste.infrastructure.mensageria;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Worker que entrega as notificações (envio simulado). Um provedor externo instável é imitado por
 * {@code app.notificacoes.taxa-falha}: a falha rejeita a mensagem, ela espera na fila de retry e volta.
 * Depois de {@code app.notificacoes.max-tentativas}, segue para a DLQ para análise manual.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.mensageria.habilitada", havingValue = "true")
public class NotificacaoWorker {

    private final RabbitTemplate rabbit;
    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;
    private final PainelTempoReal painel;
    private final double taxaFalha;
    private final int maxTentativas;

    public NotificacaoWorker(RabbitTemplate rabbit, JdbcClient jdbc, ObjectMapper objectMapper, PainelTempoReal painel,
                             @Value("${app.notificacoes.taxa-falha:0.3}") double taxaFalha,
                             @Value("${app.notificacoes.max-tentativas:3}") int maxTentativas) {
        this.rabbit = rabbit;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.painel = painel;
        this.taxaFalha = taxaFalha;
        this.maxTentativas = maxTentativas;
    }

    @RabbitListener(id = "notificacoes-worker", queues = {MensageriaConfig.FILA_PUSH, MensageriaConfig.FILA_EMAIL,
            MensageriaConfig.FILA_PAINEL})
    public void entregar(Message mensagem) {
        Notificacao n = objectMapper.readValue(mensagem.getBody(), Notificacao.class);
        String fila = mensagem.getMessageProperties().getConsumerQueue();
        int tentativa = tentativasAnteriores(mensagem, fila) + 1;

        if (jaEnviada(n.id())) {
            painel.registrar("rabbit", "Notificação %s do pedido #%d repetida, descartada (idempotência)"
                    .formatted(n.canal(), n.pedidoId()));
            return;
        }

        try {
            if (ThreadLocalRandom.current().nextDouble() < taxaFalha) {
                throw new IllegalStateException("provedor de " + n.canal() + " indisponível");
            }
            log.info("[{}] cliente={} pedido={}: {}", n.canal().toUpperCase(), n.clienteId(), n.pedidoId(), n.mensagem());
            jdbc.sql("""
                            INSERT INTO notificacao_enviada (notificacao_id, canal, pedido_id, tentativas)
                            VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING""")
                    .params(n.id(), n.canal(), n.pedidoId(), tentativa)
                    .update();
            painel.registrar("rabbit", "✔ %s entregue (tentativa %d, fila %s): %s"
                    .formatted(n.canal(), tentativa, fila, n.mensagem()));
        } catch (RuntimeException e) {
            if (tentativa >= maxTentativas) {
                Message paraDlq = MessageBuilder.fromMessage(mensagem)
                        .setHeader("x-fila-origem", fila)
                        .setHeader("x-motivo-falha", e.getMessage())
                        .setHeader("x-tentativas", tentativa)
                        .build();
                rabbit.send(MensageriaConfig.EXCHANGE_DLQ, "", paraDlq);
                painel.registrar("rabbit", "☠ %s do pedido #%d falhou %d vezes, enviada para a DLQ"
                        .formatted(n.canal(), n.pedidoId(), tentativa));
                return; // confirma (ack) a original: a cópia segue na DLQ
            }
            painel.registrar("rabbit", "✖ %s do pedido #%d falhou na tentativa %d (%s), nova tentativa em instantes"
                    .formatted(n.canal(), n.pedidoId(), tentativa, e.getMessage()));
            // Rejeita sem recolocar na fila: o RabbitMQ manda para o exchange de retry (dead letter da fila)
            throw new AmqpRejectAndDontRequeueException(e.getMessage());
        }
    }

    private boolean jaEnviada(String id) {
        return jdbc.sql("SELECT count(*) FROM notificacao_enviada WHERE notificacao_id = ?")
                .param(id).query(Integer.class).single() > 0;
    }

    /** O RabbitMQ registra no header x-death quantas vezes a mensagem foi rejeitada em cada fila. */
    private static int tentativasAnteriores(Message mensagem, String fila) {
        List<Map<String, ?>> mortes = mensagem.getMessageProperties().getXDeathHeader();
        if (mortes == null) {
            return 0;
        }
        return mortes.stream()
                .filter(m -> fila.equals(String.valueOf(m.get("queue"))) && "rejected".equals(String.valueOf(m.get("reason"))))
                .mapToInt(m -> ((Number) m.get("count")).intValue())
                .sum();
    }
}
