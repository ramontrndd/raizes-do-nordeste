package br.com.raizesnordeste.application.fidelidade;

import br.com.raizesnordeste.application.usuario.UsuarioService;
import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import br.com.raizesnordeste.domain.exception.ValidacaoException;
import br.com.raizesnordeste.domain.model.FidelidadeMovimento;
import br.com.raizesnordeste.domain.model.FinalidadeConsentimento;
import br.com.raizesnordeste.domain.model.Pedido;
import br.com.raizesnordeste.domain.model.ProgramaFidelidade;
import br.com.raizesnordeste.domain.model.TipoMovimentoFidelidade;
import br.com.raizesnordeste.infrastructure.persistence.FidelidadeMovimentoRepository;
import br.com.raizesnordeste.infrastructure.persistence.UsuarioRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

/** Programa de fidelidade. Só participa quem tem consentimento FIDELIDADE vigente (LGPD). */
@Service
@RequiredArgsConstructor
public class FidelidadeService {

    public record Saldo(long pontos, BigDecimal valorEmReais, boolean participante) {
    }

    private final FidelidadeMovimentoRepository repository;
    private final UsuarioRepository usuarioRepository;
    private final UsuarioService usuarioService;

    @Transactional(readOnly = true)
    public Saldo saldo(Long clienteId) {
        long pontos = repository.saldo(clienteId);
        return new Saldo(pontos, ProgramaFidelidade.valorEmReais(pontos),
                usuarioService.possuiConsentimento(clienteId, FinalidadeConsentimento.FIDELIDADE));
    }

    @Transactional(readOnly = true)
    public Page<FidelidadeMovimento> extrato(Long clienteId, Pageable pageable) {
        return repository.findByClienteIdOrderByCriadoEmDescIdDesc(clienteId, pageable);
    }

    /** Aplica o desconto no pedido ainda não salvo. O lançamento do resgate é feito em registrarResgate. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void aplicarResgate(Pedido pedido, int pontos) {
        if (pedido.getClienteId() == null) {
            throw new ValidacaoException("pontosResgatar", "Resgate de pontos exige cliente identificado.");
        }
        exigirParticipante(pedido.getClienteId());
        BigDecimal desconto = ProgramaFidelidade.descontoPara(pontos, pedido.getSubtotal());

        usuarioRepository.buscarParaAtualizacao(pedido.getClienteId());
        long saldo = repository.saldo(pedido.getClienteId());
        if (saldo < pontos) {
            throw new RegraNegocioException("PONTOS_INSUFICIENTES",
                    "Saldo de " + saldo + " pontos é insuficiente para resgatar " + pontos + ".");
        }
        pedido.aplicarResgate(pontos, desconto);
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void registrarResgate(Pedido pedido) {
        if (pedido.getPontosResgatados() > 0) {
            repository.save(FidelidadeMovimento.de(pedido.getClienteId(), pedido.getId(),
                    TipoMovimentoFidelidade.RESGATE, -pedido.getPontosResgatados()));
        }
    }

    /** Chamado na aprovação do pagamento. Sem consentimento vigente, nenhum ponto é gerado. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int creditarCompra(Pedido pedido) {
        Long clienteId = pedido.getClienteId();
        if (clienteId == null || !usuarioService.possuiConsentimento(clienteId, FinalidadeConsentimento.FIDELIDADE)) {
            return 0;
        }
        int pontos = ProgramaFidelidade.pontosGanhos(pedido.getTotal());
        if (pontos > 0) {
            repository.save(FidelidadeMovimento.de(clienteId, pedido.getId(), TipoMovimentoFidelidade.CREDITO, pontos));
        }
        return pontos;
    }

    /** Cancelamento: desfaz tudo o que o pedido movimentou (devolve o resgate e retira o crédito). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void estornarPedido(Pedido pedido) {
        if (pedido.getClienteId() == null) {
            return;
        }
        long liquido = repository.saldoDoPedido(pedido.getId());
        if (liquido != 0) {
            repository.save(FidelidadeMovimento.de(pedido.getClienteId(), pedido.getId(),
                    TipoMovimentoFidelidade.ESTORNO, (int) -liquido));
        }
    }

    private void exigirParticipante(Long clienteId) {
        if (!usuarioService.possuiConsentimento(clienteId, FinalidadeConsentimento.FIDELIDADE)) {
            throw new RegraNegocioException("CONSENTIMENTO_FIDELIDADE_AUSENTE",
                    "O cliente não participa do programa de fidelidade.");
        }
    }
}
