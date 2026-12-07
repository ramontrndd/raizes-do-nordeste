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
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Entity
@Table(name = "pedido_status_historico")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PedidoStatusHistorico {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false)
    private Pedido pedido;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_anterior", length = 25)
    private StatusPedido statusAnterior;

    @Enumerated(EnumType.STRING)
    @Column(name = "status_novo", nullable = false, length = 25)
    private StatusPedido statusNovo;

    // Nulo quando a mudança é feita pelo sistema (ex.: confirmação do pagamento)
    @Column(name = "usuario_id")
    private Long usuarioId;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    PedidoStatusHistorico(Pedido pedido, StatusPedido anterior, StatusPedido novo, Long usuarioId, OffsetDateTime quando) {
        this.pedido = pedido;
        this.statusAnterior = anterior;
        this.statusNovo = novo;
        this.usuarioId = usuarioId;
        this.criadoEm = quando;
    }
}
