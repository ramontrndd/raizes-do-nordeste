package br.com.raizesnordeste.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.OffsetDateTime;

/** Lançamento no extrato de pontos. O saldo é a soma dos lançamentos (positivos e negativos). */
@Entity
@Immutable
@Table(name = "fidelidade_movimento")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class FidelidadeMovimento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "cliente_id", nullable = false)
    private Long clienteId;

    @Column(name = "pedido_id")
    private Long pedidoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private TipoMovimentoFidelidade tipo;

    @Column(nullable = false)
    private int pontos;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    public static FidelidadeMovimento de(Long clienteId, Long pedidoId, TipoMovimentoFidelidade tipo, int pontos) {
        FidelidadeMovimento m = new FidelidadeMovimento();
        m.clienteId = clienteId;
        m.pedidoId = pedidoId;
        m.tipo = tipo;
        m.pontos = pontos;
        return m;
    }

    @PrePersist
    void aoCriar() {
        criadoEm = OffsetDateTime.now();
    }
}
