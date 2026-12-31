package br.com.raizesnordeste.infrastructure.mensageria;

import br.com.raizesnordeste.application.eventos.PedidoEvento;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Estado do painel da cozinha (projeção montada a partir dos eventos do Kafka) e envio ao navegador via SSE.
 * Também mostra um log de tudo que passa pelos brokers, para visualizar o fluxo.
 */
@Component
public class PainelTempoReal {

    public record LinhaLog(String hora, String origem, String texto) {
    }

    public record Snapshot(List<PedidoEvento> pedidos, List<LinhaLog> log) {
    }

    private static final Set<String> STATUS_NA_COZINHA = Set.of("PAGO", "EM_PREPARO", "PRONTO");
    private static final int LIMITE_LOG = 80;

    private final Map<Long, PedidoEvento> pedidos = new ConcurrentHashMap<>();
    private final Deque<LinhaLog> log = new ConcurrentLinkedDeque<>();
    private final List<SseEmitter> conexoes = new CopyOnWriteArrayList<>();

    public SseEmitter conectar() {
        SseEmitter emitter = new SseEmitter(0L);
        conexoes.add(emitter);
        emitter.onCompletion(() -> conexoes.remove(emitter));
        emitter.onTimeout(() -> conexoes.remove(emitter));
        emitter.onError(e -> conexoes.remove(emitter));
        enviar(emitter, "snapshot", snapshot());
        return emitter;
    }

    public Snapshot snapshot() {
        List<PedidoEvento> ativos = new ArrayList<>(pedidos.values());
        ativos.sort(Comparator.comparing(PedidoEvento::pedidoId));
        return new Snapshot(ativos, List.copyOf(log));
    }

    /** Aplica o evento à projeção. Reprocessar o mesmo evento não muda o resultado (idempotente). */
    public void aplicar(PedidoEvento evento) {
        PedidoEvento atual = pedidos.get(evento.pedidoId());
        if (atual != null && atual.ocorridoEm().isAfter(evento.ocorridoEm())) {
            return; // evento antigo (replay ou reentrega): o painel já está mais adiante
        }
        if (STATUS_NA_COZINHA.contains(evento.status())) {
            pedidos.put(evento.pedidoId(), evento);
        } else {
            pedidos.remove(evento.pedidoId());
        }
        transmitir("pedido", evento);
    }

    public void registrar(String origem, String texto) {
        LinhaLog linha = new LinhaLog(LocalTime.now().truncatedTo(ChronoUnit.SECONDS).toString(), origem, texto);
        log.addLast(linha);
        while (log.size() > LIMITE_LOG) {
            log.pollFirst();
        }
        transmitir("log", linha);
    }

    private void transmitir(String nome, Object dado) {
        conexoes.forEach(c -> enviar(c, nome, dado));
    }

    private void enviar(SseEmitter emitter, String nome, Object dado) {
        try {
            emitter.send(SseEmitter.event().name(nome).data(dado, MediaType.APPLICATION_JSON));
        } catch (Exception e) {
            conexoes.remove(emitter);
        }
    }
}
