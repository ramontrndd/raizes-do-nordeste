package br.com.raizesnordeste.application.pedido;

import br.com.raizesnordeste.domain.exception.AcessoNegadoException;
import br.com.raizesnordeste.domain.exception.RecursoNaoEncontradoException;
import br.com.raizesnordeste.domain.model.Pedido;
import br.com.raizesnordeste.domain.model.Solicitante;
import br.com.raizesnordeste.infrastructure.persistence.PedidoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Cliente acessa só os próprios pedidos (404 nos demais, sem revelar que existem); funcionário só os da unidade. */
@Component
@RequiredArgsConstructor
public class AcessoPedido {

    private final PedidoRepository pedidoRepository;

    public Pedido buscar(Long id, Solicitante solicitante) {
        return verificar(pedidoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido", id)), solicitante);
    }

    /** Carrega com bloqueio de escrita, para operações que alteram o pedido. */
    public Pedido buscarParaAtualizacao(Long id, Solicitante solicitante) {
        return verificar(pedidoRepository.buscarParaAtualizacao(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Pedido", id)), solicitante);
    }

    private Pedido verificar(Pedido pedido, Solicitante solicitante) {
        if (solicitante.ehCliente() && !pedido.pertenceAo(solicitante.id())) {
            throw new RecursoNaoEncontradoException("Pedido", pedido.getId());
        }
        if (!solicitante.ehCliente() && !solicitante.atuaNaUnidade(pedido.getUnidade().getId())) {
            throw new AcessoNegadoException("Pedido de outra unidade.");
        }
        return pedido;
    }
}
