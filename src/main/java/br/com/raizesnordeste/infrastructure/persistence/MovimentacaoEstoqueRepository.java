package br.com.raizesnordeste.infrastructure.persistence;

import br.com.raizesnordeste.domain.model.MovimentacaoEstoque;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface MovimentacaoEstoqueRepository extends JpaRepository<MovimentacaoEstoque, Long> {

    @Query(value = """
            select m from MovimentacaoEstoque m join fetch m.estoque e join fetch e.produto p
            where e.unidade.id = :unidadeId and (:produtoId is null or p.id = :produtoId)
            order by m.criadoEm desc, m.id desc""",
            countQuery = """
            select count(m) from MovimentacaoEstoque m
            where m.estoque.unidade.id = :unidadeId and (:produtoId is null or m.estoque.produto.id = :produtoId)""")
    Page<MovimentacaoEstoque> historico(Long unidadeId, Long produtoId, Pageable pageable);
}
