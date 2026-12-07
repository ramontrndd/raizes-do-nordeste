package br.com.raizesnordeste.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Immutable;

import java.time.OffsetDateTime;

/** Histórico do estoque. A quantidade tem sinal: positiva para entrada, negativa para saída. */
@Entity
@Immutable
@Table(name = "movimentacao_estoque")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MovimentacaoEstoque {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "estoque_id", nullable = false)
    private Estoque estoque;

    @Column(name = "pedido_id")
    private Long pedidoId;

    @Column(name = "usuario_id")
    private Long usuarioId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private TipoMovimentacao tipo;

    @Column(nullable = false)
    private int quantidade;

    @Column(length = 255)
    private String motivo;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    static MovimentacaoEstoque de(Estoque estoque, TipoMovimentacao tipo, int quantidade, Long usuarioId,
                                  Long pedidoId, String motivo) {
        MovimentacaoEstoque m = new MovimentacaoEstoque();
        m.estoque = estoque;
        m.tipo = tipo;
        m.quantidade = quantidade;
        m.usuarioId = usuarioId;
        m.pedidoId = pedidoId;
        m.motivo = motivo;
        return m;
    }

    @PrePersist
    void aoCriar() {
        criadoEm = OffsetDateTime.now();
    }
}
