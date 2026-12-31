package br.com.raizesnordeste.infrastructure.mensageria;

import br.com.raizesnordeste.application.eventos.PedidoEvento;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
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

/** Projeção dos pedidos na cozinha, montada a partir do Kafka e enviada ao navegador via SSE. */
@Component
public class PainelTempoReal {

    public record LinhaLog(String hora, String origem, String texto) {
    }

    // O painel é público: não inclui cliente nem valores
    public record PedidoPainel(Long pedidoId, String canalPedido, String status, List<PedidoEvento.Item> itens,
                               Instant ocorridoEm) {

        static PedidoPainel de(PedidoEvento e) {
            return new PedidoPainel(e.pedidoId(), e.canalPedido(), e.status(), e.itens(), e.ocorridoEm());
        }
    }

    public record Snapshot(List<PedidoPainel> pedidos, List<LinhaLog> log) {
    }

    private static final Set<String> STATUS_NA_COZINHA = Set.of("PAGO", "EM_PREPARO", "PRONTO");
    private static final int LIMITE_LOG = 80;

    private final Map<Long, PedidoPainel> pedidos = new ConcurrentHashMap<>();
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
        List<PedidoPainel> ativos = new ArrayList<>(pedidos.values());
        ativos.sort(Comparator.comparing(PedidoPainel::pedidoId));
        return new Snapshot(ativos, List.copyOf(log));
    }

    /** Aplica o evento à projeção. Reprocessar o mesmo evento não muda o resultado (idempotente). */
    public void aplicar(PedidoEvento evento) {
        PedidoPainel atual = pedidos.get(evento.pedidoId());
        if (atual != null && atual.ocorridoEm().isAfter(evento.ocorridoEm())) {
            return; // evento antigo (replay ou reentrega): o painel já está mais adiante
        }
        PedidoPainel novo = PedidoPainel.de(evento);
        if (STATUS_NA_COZINHA.contains(evento.status())) {
            pedidos.put(evento.pedidoId(), novo);
        } else {
            pedidos.remove(evento.pedidoId());
        }
        transmitir("pedido", novo);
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
