package br.com.raizesnordeste.application.pagamento;

import br.com.raizesnordeste.application.auditoria.AuditoriaService;
import br.com.raizesnordeste.application.eventos.EventosPedido;
import br.com.raizesnordeste.application.eventos.PedidoEvento;
import br.com.raizesnordeste.application.fidelidade.FidelidadeService;
import br.com.raizesnordeste.application.pagamento.GatewayPagamento.RespostaGateway;
import br.com.raizesnordeste.application.pagamento.GatewayPagamento.Simulacao;
import br.com.raizesnordeste.application.pagamento.GatewayPagamento.Solicitacao;
import br.com.raizesnordeste.application.pedido.AcessoPedido;
import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import br.com.raizesnordeste.domain.model.Pagamento;
import br.com.raizesnordeste.domain.model.Pedido;
import br.com.raizesnordeste.domain.model.Solicitante;
import br.com.raizesnordeste.domain.model.StatusPagamento;
import br.com.raizesnordeste.domain.model.StatusPedido;
import br.com.raizesnordeste.infrastructure.persistence.PagamentoRepository;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

@Slf4j
@Service
public class PagamentoService {

    public record Resultado(Pagamento pagamento, boolean repeticao) {
    }

    private final AcessoPedido acessoPedido;
    private final PagamentoRepository pagamentoRepository;
    private final GatewayPagamento gateway;
    private final AuditoriaService auditoriaService;
    private final FidelidadeService fidelidadeService;
    private final EventosPedido eventosPedido;
    private final long timeoutMs;
    private final ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor();

    public PagamentoService(AcessoPedido acessoPedido, PagamentoRepository pagamentoRepository, GatewayPagamento gateway,
                            AuditoriaService auditoriaService, FidelidadeService fidelidadeService, EventosPedido eventosPedido,
                            @Value("${app.pagamento.timeout-ms:2000}") long timeoutMs) {
        this.acessoPedido = acessoPedido;
        this.pagamentoRepository = pagamentoRepository;
        this.gateway = gateway;
        this.auditoriaService = auditoriaService;
        this.fidelidadeService = fidelidadeService;
        this.eventosPedido = eventosPedido;
        this.timeoutMs = timeoutMs;
    }

    /**
     * Solicita o pagamento ao gateway. A mesma Idempotency-Key devolve o resultado já obtido sem nova cobrança;
     * uma tentativa que terminou em ERRO (timeout ou falha) é refeita com a mesma chave.
     */
    @Transactional
    public Resultado pagar(Long pedidoId, String idempotencyKey, Simulacao simulacao, Solicitante solicitante) {
        Pedido pedido = acessoPedido.buscarParaAtualizacao(pedidoId, solicitante);

        Pagamento pagamento = pagamentoRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (pagamento != null) {
            if (!pagamento.getPedido().getId().equals(pedidoId)) {
                throw new RegraNegocioException("IDEMPOTENCY_KEY_REUTILIZADA",
                        "Esta Idempotency-Key já foi usada em outro pedido.");
            }
            if (pagamento.getStatus().definitivo()) {
                return new Resultado(pagamento, true);
            }
        }
        if (pedido.getStatus() != StatusPedido.AGUARDANDO_PAGAMENTO) {
            throw new RegraNegocioException("PEDIDO_NAO_AGUARDA_PAGAMENTO",
                    "O pedido está " + pedido.getStatus() + " e não aceita pagamento.");
        }
        if (pagamento == null) {
            pagamento = pagamentoRepository.save(Pagamento.iniciar(pedido, idempotencyKey));
        }

        try {
            Solicitacao solicitacao = new Solicitacao(pedido.getId(), pagamento.getValor(), pagamento.getFormaPagamento(),
                    idempotencyKey, simulacao);
            RespostaGateway resposta = chamarComTimeout(() -> gateway.autorizar(solicitacao));
            if (resposta.aprovado()) {
                pagamento.aprovar(resposta.transacaoId(), resposta.mensagem(), resposta.payload());
                // Mudança feita pelo sistema: o histórico fica sem usuário
                pedido.mudarStatus(StatusPedido.PAGO, null);
                fidelidadeService.creditarCompra(pedido);
                eventosPedido.registrar(PedidoEvento.PEDIDO_PAGO, pedido);
            } else {
                pagamento.recusar(resposta.transacaoId(), resposta.mensagem(), resposta.payload());
                eventosPedido.registrar(PedidoEvento.PAGAMENTO_RECUSADO, pedido);
            }
        } catch (GatewayIndisponivelException e) {
            log.warn("Gateway indisponível para o pedido {}: {}", pedidoId, e.getMessage());
            pagamento.falhar(e.getMessage());
        }

        auditoriaService.registrar(solicitante.id(), "PAGAMENTO_" + pagamento.getStatus(), "PAGAMENTO",
                pagamento.getId(), detalhes(pagamento));
        return new Resultado(pagamento, false);
    }

    /** Usado no cancelamento de pedido pago. Se o gateway falhar, o cancelamento inteiro é desfeito. */
    @Transactional
    public void estornarAprovado(Pedido pedido, Long usuarioId) {
        pagamentoRepository.findByPedidoIdAndStatus(pedido.getId(), StatusPagamento.APROVADO).ifPresent(pagamento -> {
            RespostaGateway resposta = chamarComTimeout(
                    () -> gateway.estornar(pagamento.getTransacaoExternaId(), pagamento.getValor()));
            pagamento.estornar(resposta.mensagem());
            auditoriaService.registrar(usuarioId, "PAGAMENTO_ESTORNADO", "PAGAMENTO", pagamento.getId(), detalhes(pagamento));
        });
    }

    @Transactional(readOnly = true)
    public List<Pagamento> listar(Long pedidoId, Solicitante solicitante) {
        acessoPedido.buscar(pedidoId, solicitante);
        return pagamentoRepository.findByPedidoIdOrderByCriadoEmAscIdAsc(pedidoId);
    }

    private RespostaGateway chamarComTimeout(Supplier<RespostaGateway> chamada) {
        Map<String, String> mdc = MDC.getCopyOfContextMap();
        CompletableFuture<RespostaGateway> futuro = CompletableFuture.supplyAsync(() -> {
            if (mdc != null) {
                MDC.setContextMap(mdc);
            }
            try {
                return chamada.get();
            } finally {
                MDC.clear();
            }
        }, executor);
        try {
            return futuro.get(timeoutMs, TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            futuro.cancel(true);
            throw new GatewayIndisponivelException("O gateway de pagamento não respondeu em " + timeoutMs + " ms.");
        } catch (ExecutionException e) {
            throw new GatewayIndisponivelException("Falha na comunicação com o gateway de pagamento.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new GatewayIndisponivelException("Chamada ao gateway interrompida.");
        }
    }

    private Map<String, Object> detalhes(Pagamento p) {
        Map<String, Object> detalhes = new LinkedHashMap<>();
        detalhes.put("pedidoId", p.getPedido().getId());
        detalhes.put("valor", p.getValor());
        detalhes.put("formaPagamento", p.getFormaPagamento());
        detalhes.put("status", p.getStatus());
        detalhes.put("transacaoExternaId", p.getTransacaoExternaId());
        return detalhes;
    }
}
