package br.com.raizesnordeste.infrastructure.mensageria;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.FanoutExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Topologia da mensageria.
 *
 * <p><b>Kafka</b> guarda os fatos do negócio (o que aconteceu com cada pedido). A chave da mensagem é o id do pedido,
 * então todos os eventos de um mesmo pedido caem na mesma partição e são lidos em ordem. Vários consumidores
 * (painel da cozinha, roteador de notificações) leem o mesmo tópico, cada um no seu consumer group.
 *
 * <p><b>RabbitMQ</b> distribui trabalho a executar (enviar uma notificação). Cada mensagem é processada por um único
 * worker. Falhas voltam para a fila depois de um intervalo (fila de retry com TTL) e, esgotadas as tentativas,
 * vão para a dead letter queue.
 *
 * <pre>
 *  raizes.notificacoes (topic) ─ notificacao.push   ─▶ notificacoes.push   ─┐
 *                              ─ notificacao.email  ─▶ notificacoes.email  ─┼─ rejeitada ─▶ raizes.notificacoes.retry
 *                              ─ notificacao.painel ─▶ notificacoes.painel ─┘                     │
 *          ▲                                                                                      ▼
 *          └──────────────────────── TTL 5 s expira ◀──────────────────────────────── notificacoes.retry
 *  após N tentativas o worker publica em raizes.notificacoes.dlq ─▶ notificacoes.dlq
 * </pre>
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.mensageria.habilitada", havingValue = "true")
public class MensageriaConfig {

    public static final String EXCHANGE_NOTIFICACOES = "raizes.notificacoes";
    public static final String EXCHANGE_RETRY = "raizes.notificacoes.retry";
    public static final String EXCHANGE_DLQ = "raizes.notificacoes.dlq";

    public static final String FILA_PUSH = "notificacoes.push";
    public static final String FILA_EMAIL = "notificacoes.email";
    public static final String FILA_PAINEL = "notificacoes.painel";
    public static final String FILA_RETRY = "notificacoes.retry";
    public static final String FILA_DLQ = "notificacoes.dlq";

    @Bean
    NewTopic topicoPedidos(@Value("${app.mensageria.topico-pedidos}") String topico) {
        return TopicBuilder.name(topico).partitions(3).replicas(1).build();
    }

    @Bean
    Declarables topologiaNotificacoes(@Value("${app.notificacoes.retry-ms:5000}") int retryMs) {
        TopicExchange principal = new TopicExchange(EXCHANGE_NOTIFICACOES, true, false);
        TopicExchange retry = new TopicExchange(EXCHANGE_RETRY, true, false);
        FanoutExchange dlq = new FanoutExchange(EXCHANGE_DLQ, true, false);

        Queue push = filaDeTrabalho(FILA_PUSH);
        Queue email = filaDeTrabalho(FILA_EMAIL);
        Queue painel = filaDeTrabalho(FILA_PAINEL);
        // Mensagem rejeitada espera aqui e, quando o TTL vence, volta ao exchange principal com a routing key original
        Queue filaRetry = QueueBuilder.durable(FILA_RETRY).ttl(retryMs).deadLetterExchange(EXCHANGE_NOTIFICACOES).build();
        Queue filaDlq = QueueBuilder.durable(FILA_DLQ).build();

        return new Declarables(principal, retry, dlq, push, email, painel, filaRetry, filaDlq,
                vincular(push, principal, "notificacao.push"),
                vincular(email, principal, "notificacao.email"),
                vincular(painel, principal, "notificacao.painel"),
                vincular(filaRetry, retry, "#"),
                BindingBuilder.bind(filaDlq).to(dlq));
    }

    private static Queue filaDeTrabalho(String nome) {
        return QueueBuilder.durable(nome).deadLetterExchange(EXCHANGE_RETRY).build();
    }

    private static Binding vincular(Queue fila, TopicExchange exchange, String routingKey) {
        return BindingBuilder.bind(fila).to(exchange).with(routingKey);
    }
}
