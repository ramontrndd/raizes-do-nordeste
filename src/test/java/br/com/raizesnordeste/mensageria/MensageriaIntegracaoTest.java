package br.com.raizesnordeste.mensageria;

import br.com.raizesnordeste.TestcontainersConfiguration;
import br.com.raizesnordeste.TokenTeste;
import br.com.raizesnordeste.infrastructure.mensageria.MensageriaConfig;
import br.com.raizesnordeste.infrastructure.mensageria.Notificacao;
import br.com.raizesnordeste.infrastructure.mensageria.PainelTempoReal;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.rabbitmq.RabbitMQContainer;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Fluxo assíncrono com brokers reais: outbox → Kafka → painel e notificações → RabbitMQ → worker. */
@SpringBootTest(properties = {
        "app.mensageria.habilitada=true",
        "app.notificacoes.taxa-falha=0",
        "app.mensageria.outbox.intervalo-ms=100"
})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
class MensageriaIntegracaoTest {

    private static final String MARIA = "maria@cliente.example";
    private static final String COZINHA = "cozinha.recife@raizes.example";

    // Mesmas imagens do docker-compose.yml
    @Container
    @ServiceConnection
    static KafkaContainer kafka = new KafkaContainer("apache/kafka:4.1.1");

    @Container
    @ServiceConnection
    static RabbitMQContainer rabbit = new RabbitMQContainer("rabbitmq:4.1-management-alpine");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PainelTempoReal painel;

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    private long criarPedidoPago() throws Exception {
        String token = TokenTeste.bearer(mvc, MARIA);
        String corpo = mvc.perform(post("/pedidos").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"unidadeId": 1, "canalPedido": "APP", "formaPagamento": "PIX",
                                 "itens": [{"produtoId": 1, "quantidade": 1}]}"""))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        long pedidoId = ((Number) JsonPath.read(corpo, "$.id")).longValue();
        mvc.perform(post("/pedidos/" + pedidoId + "/pagamentos").header(HttpHeaders.AUTHORIZATION, token)
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"simulacao\": \"APROVAR\"}"))
                .andExpect(status().is2xxSuccessful());
        return pedidoId;
    }

    private int contar(String sql, Object... args) {
        return jdbc.queryForObject(sql, Integer.class, args);
    }

    @Test
    @DisplayName("Pedido pago: eventos saem da outbox para o Kafka, o painel é atualizado e o push é entregue via RabbitMQ")
    void fluxoCompleto() throws Exception {
        long pedidoId = criarPedidoPago();

        // A API grava os eventos na outbox dentro da transação; o relay publica em seguida
        assertThat(contar("SELECT count(*) FROM outbox_evento WHERE agregado_id = ?", String.valueOf(pedidoId)))
                .isEqualTo(2);
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            assertThat(contar("SELECT count(*) FROM outbox_evento WHERE agregado_id = ? AND publicado_em IS NULL",
                    String.valueOf(pedidoId))).isZero();
            assertThat(painel.snapshot().pedidos())
                    .anySatisfy(p -> {
                        assertThat(p.pedidoId()).isEqualTo(pedidoId);
                        assertThat(p.status()).isEqualTo("PAGO");
                    });
            assertThat(contar("SELECT count(*) FROM notificacao_enviada WHERE pedido_id = ? AND canal = 'push'", pedidoId))
                    .isEqualTo(1);
        });

        // O painel é público: não pode expor o cliente nem o valor
        String corpoPainel = mvc.perform(get("/painel")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(corpoPainel).contains("\"pedidoId\":" + pedidoId).doesNotContain("clienteId", "total", "R$");

        // A cozinha avança o pedido e o painel acompanha
        mvc.perform(patch("/pedidos/" + pedidoId + "/status").header(HttpHeaders.AUTHORIZATION, TokenTeste.bearer(mvc, COZINHA))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"EM_PREPARO\"}"))
                .andExpect(status().isOk());
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(painel.snapshot().pedidos())
                        .anySatisfy(p -> {
                            assertThat(p.pedidoId()).isEqualTo(pedidoId);
                            assertThat(p.status()).isEqualTo("EM_PREPARO");
                        }));
    }

    @Test
    @DisplayName("Notificação entregue duas vezes pelo broker gera um único envio (worker idempotente)")
    void notificacaoRepetidaEhDescartada() throws Exception {
        long pedidoId = criarPedidoPago();
        await().atMost(Duration.ofSeconds(20)).until(() ->
                contar("SELECT count(*) FROM notificacao_enviada WHERE pedido_id = ?", pedidoId) == 1);
        String id = jdbc.queryForObject("SELECT notificacao_id FROM notificacao_enviada WHERE pedido_id = ?",
                String.class, pedidoId);

        // Simula a reentrega (at-least-once): a mesma notificação chega de novo
        String repetida = objectMapper.writeValueAsString(new Notificacao(id, pedidoId, null, "push", "repetida"));
        rabbitTemplate.convertAndSend(MensageriaConfig.EXCHANGE_NOTIFICACOES, "notificacao.push", repetida);

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() ->
                assertThat(painel.snapshot().log())
                        .anySatisfy(l -> assertThat(l.texto()).contains("pedido #" + pedidoId + " repetida")));
        assertThat(contar("SELECT count(*) FROM notificacao_enviada WHERE pedido_id = ?", pedidoId)).isEqualTo(1);
    }
}
