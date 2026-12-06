package br.com.raizesnordeste.application.catalogo;

import br.com.raizesnordeste.domain.exception.RecursoNaoEncontradoException;
import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import br.com.raizesnordeste.domain.model.CategoriaProduto;
import br.com.raizesnordeste.domain.model.Produto;
import br.com.raizesnordeste.infrastructure.persistence.ProdutoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class ProdutoService {

    public record DadosProduto(String nome, String descricao, CategoriaProduto categoria, boolean exigeCozinhaCompleta,
                               LocalDate disponivelDe, LocalDate disponivelAte) {
    }

    private final ProdutoRepository produtoRepository;

    @Transactional(readOnly = true)
    public Page<Produto> listarAtivos(CategoriaProduto categoria, Pageable pageable) {
        return categoria == null
                ? produtoRepository.findByAtivoTrue(pageable)
                : produtoRepository.findByAtivoTrueAndCategoria(categoria, pageable);
    }

    @Transactional(readOnly = true)
    public Produto buscar(Long id) {
        return produtoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Produto", id));
    }

    @Transactional
    public Produto criar(DadosProduto d) {
        if (produtoRepository.existsByNomeIgnoreCase(d.nome().trim())) {
            throw nomeDuplicado();
        }
        return produtoRepository.save(Produto.criar(d.nome(), d.descricao(), d.categoria(), d.exigeCozinhaCompleta(),
                d.disponivelDe(), d.disponivelAte()));
    }

    @Transactional
    public Produto atualizar(Long id, DadosProduto d) {
        Produto produto = buscar(id);
        if (produtoRepository.existsByNomeIgnoreCaseAndIdNot(d.nome().trim(), id)) {
            throw nomeDuplicado();
        }
        produto.atualizar(d.nome(), d.descricao(), d.categoria(), d.exigeCozinhaCompleta(),
                d.disponivelDe(), d.disponivelAte());
        return produto;
    }

    @Transactional
    public void desativar(Long id) {
        buscar(id).desativar();
    }

    private RegraNegocioException nomeDuplicado() {
        return new RegraNegocioException("PRODUTO_JA_CADASTRADO", "Já existe um produto com este nome.");
    }
}
