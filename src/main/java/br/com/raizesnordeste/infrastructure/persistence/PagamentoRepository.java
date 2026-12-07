package br.com.raizesnordeste.infrastructure.persistence;

import br.com.raizesnordeste.domain.model.Pagamento;
import br.com.raizesnordeste.domain.model.StatusPagamento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PagamentoRepository extends JpaRepository<Pagamento, Long> {

    Optional<Pagamento> findByIdempotencyKey(String idempotencyKey);

    List<Pagamento> findByPedidoIdOrderByCriadoEmAscIdAsc(Long pedidoId);

    Optional<Pagamento> findByPedidoIdAndStatus(Long pedidoId, StatusPagamento status);
}
