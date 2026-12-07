package br.com.raizesnordeste.application.estoque;

import br.com.raizesnordeste.application.auditoria.AuditoriaService;
import br.com.raizesnordeste.application.catalogo.UnidadeService;
import br.com.raizesnordeste.domain.exception.RecursoNaoEncontradoException;
import br.com.raizesnordeste.domain.exception.ValidacaoException;
import br.com.raizesnordeste.domain.model.Estoque;
import br.com.raizesnordeste.domain.model.MovimentacaoEstoque;
import br.com.raizesnordeste.domain.model.TipoMovimentacao;
import br.com.raizesnordeste.infrastructure.persistence.EstoqueRepository;
import br.com.raizesnordeste.infrastructure.persistence.MovimentacaoEstoqueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class EstoqueService {

    public record NovaMovimentacao(Long produtoId, TipoMovimentacao tipo, int quantidade, String motivo) {
    }

    public record Resultado(MovimentacaoEstoque movimentacao, int saldoAnterior, int saldoAtual) {
    }

    private final UnidadeService unidadeService;
    private final EstoqueRepository estoqueRepository;
    private final MovimentacaoEstoqueRepository movimentacaoRepository;
    private final AuditoriaService auditoriaService;

    @Transactional(readOnly = true)
    public Page<Estoque> listar(Long unidadeId, Pageable pageable) {
        unidadeService.buscar(unidadeId);
        return estoqueRepository.listarPorUnidade(unidadeId, pageable);
    }

    @Transactional(readOnly = true)
    public Page<MovimentacaoEstoque> historico(Long unidadeId, Long produtoId, Pageable pageable) {
        unidadeService.buscar(unidadeId);
        return movimentacaoRepository.historico(unidadeId, produtoId, pageable);
    }

    /** Lançamento manual do gerente (entrada, saída ou ajuste de inventário), sempre auditado. */
    @Transactional
    public Resultado movimentar(Long unidadeId, NovaMovimentacao m, Long usuarioId) {
        if (!m.tipo().manual()) {
            throw new ValidacaoException("tipo", "Lançamento manual aceita apenas ENTRADA, SAIDA ou AJUSTE.");
        }
        unidadeService.buscar(unidadeId);
        Estoque estoque = estoqueRepository.buscarParaAtualizacao(unidadeId, m.produtoId())
                .orElseThrow(() -> new RecursoNaoEncontradoException("Estoque do produto na unidade", m.produtoId()));

        int saldoAnterior = estoque.getQuantidade();
        MovimentacaoEstoque movimentacao = switch (m.tipo()) {
            case ENTRADA -> estoque.registrarEntrada(m.quantidade(), usuarioId, m.motivo());
            case SAIDA -> estoque.registrarSaida(m.quantidade(), usuarioId, m.motivo());
            default -> estoque.ajustarPara(m.quantidade(), usuarioId, m.motivo());
        };
        movimentacaoRepository.save(movimentacao);

        Map<String, Object> detalhes = new LinkedHashMap<>();
        detalhes.put("unidadeId", unidadeId);
        detalhes.put("produtoId", m.produtoId());
        detalhes.put("tipo", m.tipo());
        detalhes.put("quantidade", movimentacao.getQuantidade());
        detalhes.put("saldoAnterior", saldoAnterior);
        detalhes.put("saldoAtual", estoque.getQuantidade());
        detalhes.put("motivo", m.motivo());
        auditoriaService.registrar(usuarioId, "ESTOQUE_" + m.tipo(), "ESTOQUE", estoque.getId(), detalhes);

        return new Resultado(movimentacao, saldoAnterior, estoque.getQuantidade());
    }
}
