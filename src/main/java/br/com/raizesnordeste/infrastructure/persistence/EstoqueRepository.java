package br.com.raizesnordeste.infrastructure.persistence;

import br.com.raizesnordeste.domain.model.Estoque;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface EstoqueRepository extends JpaRepository<Estoque, Long> {

    List<Estoque> findByUnidadeId(Long unidadeId);

    Optional<Estoque> findByUnidadeIdAndProdutoId(Long unidadeId, Long produtoId);

    @Query(value = "select e from Estoque e join fetch e.produto p where e.unidade.id = :unidadeId order by p.nome",
            countQuery = "select count(e) from Estoque e where e.unidade.id = :unidadeId")
    Page<Estoque> listarPorUnidade(Long unidadeId, Pageable pageable);

    // Bloqueia a linha até o fim da transação: duas baixas simultâneas não leem o mesmo saldo
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Estoque e join fetch e.produto where e.unidade.id = :unidadeId and e.produto.id = :produtoId")
    Optional<Estoque> buscarParaAtualizacao(Long unidadeId, Long produtoId);
}
