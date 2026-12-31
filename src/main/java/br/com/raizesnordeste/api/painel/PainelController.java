package br.com.raizesnordeste.api.painel;

import br.com.raizesnordeste.infrastructure.mensageria.PainelTempoReal;
import io.swagger.v3.oas.annotations.Operation;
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

    private final PainelTempoReal painel;

    @GetMapping
    @Operation(summary = "Estado atual do painel (pedidos na cozinha e últimas mensagens dos brokers)")
    public PainelTempoReal.Snapshot estado() {
        return painel.snapshot();
    }

    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Stream SSE com cada evento consumido do Kafka e cada notificação processada no RabbitMQ")
    public SseEmitter stream() {
        return painel.conectar();
    }
}
