package br.com.raizesnordeste.application.catalogo;

import br.com.raizesnordeste.domain.exception.RecursoNaoEncontradoException;
import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import br.com.raizesnordeste.domain.model.CardapioUnidade;
import br.com.raizesnordeste.domain.model.Estoque;
import br.com.raizesnordeste.domain.model.Produto;
import br.com.raizesnordeste.domain.model.Unidade;
import br.com.raizesnordeste.infrastructure.persistence.CardapioUnidadeRepository;
import br.com.raizesnordeste.infrastructure.persistence.EstoqueRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class CardapioService {

    public record ItemCardapio(CardapioUnidade item, int quantidadeEstoque) {
    }

    public record Cardapio(Unidade unidade, LocalDate data, List<ItemCardapio> itens) {
    }

    private final UnidadeService unidadeService;
    private final ProdutoService produtoService;
    private final CardapioUnidadeRepository cardapioRepository;
    private final EstoqueRepository estoqueRepository;
    private final Clock clock;

    /** Itens vendáveis na data: ativos, dentro da janela sazonal e compatíveis com a cozinha da unidade. */
    @Transactional(readOnly = true)
    public Cardapio consultar(Long unidadeId, LocalDate data) {
        Unidade unidade = unidadeService.buscar(unidadeId);
        if (!unidade.isAtiva()) {
            throw new RecursoNaoEncontradoException("Unidade", unidadeId);
        }
        LocalDate referencia = data != null ? data : LocalDate.now(clock);
        Map<Long, Integer> saldos = estoqueRepository.findByUnidadeId(unidadeId).stream()
                .collect(Collectors.toMap(e -> e.getProduto().getId(), Estoque::getQuantidade));

        List<ItemCardapio> itens = cardapioRepository.listarPorUnidade(unidadeId).stream()
                .filter(CardapioUnidade::isAtivo)
                .filter(c -> c.getProduto().disponivelEm(referencia))
                .filter(c -> unidade.podeOferecer(c.getProduto()))
                .map(c -> new ItemCardapio(c, saldos.getOrDefault(c.getProduto().getId(), 0)))
                .toList();
        return new Cardapio(unidade, referencia, itens);
    }

    @Transactional
    public ItemCardapio incluir(Long unidadeId, Long produtoId, BigDecimal preco) {
        Unidade unidade = unidadeService.buscar(unidadeId);
        Produto produto = produtoService.buscar(produtoId);

        CardapioUnidade item = cardapioRepository.findByUnidadeIdAndProdutoId(unidadeId, produtoId)
                .map(existente -> reativar(existente, preco))
                .orElseGet(() -> cardapioRepository.save(CardapioUnidade.incluir(unidade, produto, preco)));

        // Todo item de cardápio tem um registro de estoque, mesmo que zerado
        Estoque estoque = estoqueRepository.findByUnidadeIdAndProdutoId(unidadeId, produtoId)
                .orElseGet(() -> estoqueRepository.save(Estoque.vazio(unidade, produto)));
        return new ItemCardapio(item, estoque.getQuantidade());
    }

    @Transactional
    public ItemCardapio atualizar(Long unidadeId, Long produtoId, BigDecimal preco, boolean ativo) {
        CardapioUnidade item = buscarItem(unidadeId, produtoId);
        item.atualizar(preco, ativo);
        return new ItemCardapio(item, saldo(unidadeId, produtoId));
    }

    @Transactional
    public void remover(Long unidadeId, Long produtoId) {
        buscarItem(unidadeId, produtoId).remover();
    }

    private CardapioUnidade reativar(CardapioUnidade existente, BigDecimal preco) {
        if (existente.isAtivo()) {
            throw new RegraNegocioException("PRODUTO_JA_NO_CARDAPIO", "O produto já faz parte do cardápio desta unidade.");
        }
        existente.atualizar(preco, true);
        return existente;
    }

    private CardapioUnidade buscarItem(Long unidadeId, Long produtoId) {
        unidadeService.buscar(unidadeId);
        return cardapioRepository.findByUnidadeIdAndProdutoId(unidadeId, produtoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Item de cardápio do produto", produtoId));
    }

    private int saldo(Long unidadeId, Long produtoId) {
        return estoqueRepository.findByUnidadeIdAndProdutoId(unidadeId, produtoId)
                .map(Estoque::getQuantidade).orElse(0);
    }
}
