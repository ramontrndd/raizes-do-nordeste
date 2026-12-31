package br.com.raizesnordeste.infrastructure.mensageria;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * Lê a tabela outbox e publica no Kafka o que ainda não foi publicado.
 *
 * <p>Garantia <b>at-least-once</b>: se o Kafka confirmar o envio e a aplicação cair antes de marcar a linha, o evento é
 * publicado de novo na próxima rodada. Por isso todo consumidor trata o {@code eventoId} de forma idempotente.
 * {@code FOR UPDATE SKIP LOCKED} permite rodar várias instâncias da API sem que duas publiquem o mesmo lote.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "app.mensageria.habilitada", havingValue = "true")
public class OutboxRelay {

    private record Pendente(long id, String agregadoId, String tipo, String payload) {
    }

    private final JdbcClient jdbc;
    private final KafkaTemplate<String, String> kafka;
    private final String topico;

    public OutboxRelay(JdbcClient jdbc, KafkaTemplate<String, String> kafka,
                       @Value("${app.mensageria.topico-pedidos}") String topico) {
        this.jdbc = jdbc;
        this.kafka = kafka;
        this.topico = topico;
    }

    @Scheduled(fixedDelayString = "${app.mensageria.outbox.intervalo-ms:500}")
    @Transactional
    public void publicarPendentes() {
        List<Pendente> pendentes = jdbc.sql("""
                        SELECT id, agregado_id, tipo, payload::text AS payload
                          FROM outbox_evento
                         WHERE publicado_em IS NULL
                         ORDER BY id
                         LIMIT 100
                           FOR UPDATE SKIP LOCKED""")
                .query(Pendente.class)
                .list();

        for (Pendente p : pendentes) {
            ProducerRecord<String, String> registro = new ProducerRecord<>(topico, p.agregadoId(), p.payload());
            registro.headers().add("tipo", p.tipo().getBytes(StandardCharsets.UTF_8));
            try {
                // Espera a confirmação do broker (acks=all) antes de marcar como publicado
                var resultado = kafka.send(registro).get(10, TimeUnit.SECONDS);
                jdbc.sql("UPDATE outbox_evento SET publicado_em = now() WHERE id = ?").param(p.id()).update();
                log.info("Outbox -> Kafka: {} do pedido {} (partição {}, offset {})", p.tipo(), p.agregadoId(),
                        resultado.getRecordMetadata().partition(), resultado.getRecordMetadata().offset());
            } catch (Exception e) {
                // Para no primeiro erro para não publicar fora de ordem. O que foi marcado até aqui é confirmado no commit.
                log.warn("Kafka indisponível, {} evento(s) aguardando na outbox: {}", pendentes.size(), e.getMessage());
                if (e instanceof InterruptedException) {
                    Thread.currentThread().interrupt();
                }
                return;
            }
        }
    }
}
