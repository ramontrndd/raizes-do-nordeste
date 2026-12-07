package br.com.raizesnordeste.infrastructure.persistence;

import br.com.raizesnordeste.domain.model.FidelidadeMovimento;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FidelidadeMovimentoRepository extends JpaRepository<FidelidadeMovimento, Long> {

    @Query("select coalesce(sum(f.pontos), 0) from FidelidadeMovimento f where f.clienteId = :clienteId")
    long saldo(Long clienteId);

    @Query("select coalesce(sum(f.pontos), 0) from FidelidadeMovimento f where f.pedidoId = :pedidoId")
    long saldoDoPedido(Long pedidoId);

    Page<FidelidadeMovimento> findByClienteIdOrderByCriadoEmDescIdDesc(Long clienteId, Pageable pageable);
}
