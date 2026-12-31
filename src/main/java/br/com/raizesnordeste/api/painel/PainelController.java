package br.com.raizesnordeste.api.painel;

import br.com.raizesnordeste.infrastructure.mensageria.PainelTempoReal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Painel da cozinha em tempo real (demonstração). A página fica em /painel.html. */
@RestController
@RequestMapping("/painel")
@RequiredArgsConstructor
@Tag(name = "Painel da cozinha", description = "Projeção dos eventos do Kafka, atualizada ao vivo via Server-Sent Events")
public class PainelController {

    private static final String EXEMPLO = """
            {
              "pedidos": [{
                "pedidoId": 42, "canalPedido": "APP", "status": "PAGO",
                "itens": [{ "produto": "Tapioca de Carne de Sol", "quantidade": 1 }],
                "ocorridoEm": "2026-12-07T15:00:00Z"
              }],
              "log": [{ "hora": "12:00:01", "origem": "kafka", "texto": "PEDIDO_PAGO pedido #42 (partição 1, offset 7)" }]
            }""";

    private final PainelTempoReal painel;

    @GetMapping
    @Operation(summary = "Estado atual do painel (pedidos na cozinha e últimas mensagens dos brokers)")
    @ApiResponse(responseCode = "200", description = "Pedidos na cozinha, sem dados do cliente nem valores",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = PainelTempoReal.Snapshot.class),
                    examples = @ExampleObject(value = EXEMPLO)))
    public PainelTempoReal.Snapshot estado() {
        return painel.snapshot();
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Stream SSE com cada evento consumido do Kafka e cada notificação processada no RabbitMQ")
    @ApiResponse(responseCode = "200", description = "Eventos SSE: snapshot (estado inicial), pedido e log",
            content = @Content(mediaType = MediaType.TEXT_EVENT_STREAM_VALUE,
                    examples = @ExampleObject(value = "event: log\ndata: {\"hora\":\"12:00:01\",\"origem\":\"kafka\",\"texto\":\"PEDIDO_PAGO pedido #42\"}")))
    public SseEmitter stream() {
        return painel.conectar();
    }
}
