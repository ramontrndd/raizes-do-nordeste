package br.com.raizesnordeste.infrastructure.persistence;

import br.com.raizesnordeste.domain.model.CardapioUnidade;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface CardapioUnidadeRepository extends JpaRepository<CardapioUnidade, Long> {

    @Query("""
            select c from CardapioUnidade c join fetch c.produto p
            where c.unidade.id = :unidadeId
            order by p.categoria, p.nome""")
    List<CardapioUnidade> listarPorUnidade(Long unidadeId);

    Optional<CardapioUnidade> findByUnidadeIdAndProdutoId(Long unidadeId, Long produtoId);
}
