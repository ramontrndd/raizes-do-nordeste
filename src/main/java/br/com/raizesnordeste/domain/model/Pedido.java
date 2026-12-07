package br.com.raizesnordeste.domain.model;

import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Pedido multicanal. Valores são sempre calculados no servidor a partir do cardápio da unidade. */
@Entity
@Table(name = "pedido")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Pedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_id", nullable = false)
    private Unidade unidade;

    // Opcional: balcão e totem aceitam cliente não identificado
    @Column(name = "cliente_id")
    private Long clienteId;

    @Column(name = "criado_por_id", nullable = false)
    private Long criadoPorId;

    @Enumerated(EnumType.STRING)
    @Column(name = "canal_pedido", nullable = false, length = 10)
    private CanalPedido canalPedido;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private StatusPedido status;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pagamento", nullable = false, length = 20)
    private FormaPagamento formaPagamento;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal = BigDecimal.ZERO;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal desconto = BigDecimal.ZERO;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total = BigDecimal.ZERO;

    @Column(name = "pontos_resgatados", nullable = false)
    private int pontosResgatados;

    @Column(name = "motivo_cancelamento", length = 255)
    private String motivoCancelamento;

    @Version
    @Column(nullable = false)
    private long versao;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private OffsetDateTime atualizadoEm;

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("id")
    private List<ItemPedido> itens = new ArrayList<>();

    @OneToMany(mappedBy = "pedido", cascade = CascadeType.ALL)
    @OrderBy("criadoEm, id")
    private List<PedidoStatusHistorico> historico = new ArrayList<>();

    public static Pedido abrir(Unidade unidade, Long clienteId, Long criadoPorId, CanalPedido canal, FormaPagamento forma) {
        Pedido p = new Pedido();
        p.unidade = unidade;
        p.clienteId = clienteId;
        p.criadoPorId = criadoPorId;
        p.canalPedido = canal;
        p.formaPagamento = forma;
        p.criadoEm = OffsetDateTime.now();
        p.atualizadoEm = p.criadoEm;
        p.status = StatusPedido.AGUARDANDO_PAGAMENTO;
        p.historico.add(new PedidoStatusHistorico(p, null, p.status, criadoPorId, p.criadoEm));
        return p;
    }

    /** Produto repetido soma a quantidade na mesma linha. */
    public void adicionarItem(Produto produto, int quantidade, BigDecimal precoUnitario) {
        itens.stream()
                .filter(i -> i.getProduto().getId().equals(produto.getId()))
                .findFirst()
                .ifPresentOrElse(i -> i.somar(quantidade),
                        () -> itens.add(new ItemPedido(this, produto, quantidade, precoUnitario)));
        recalcular();
    }

    /** Desconto por resgate de pontos. Aplicado depois dos itens, pois o limite depende do subtotal. */
    public void aplicarResgate(int pontos, BigDecimal valorDesconto) {
        pontosResgatados = pontos;
        desconto = valorDesconto;
        recalcular();
    }

    public void mudarStatus(StatusPedido novo, Long usuarioId) {
        if (!status.podeIrPara(novo)) {
            throw new RegraNegocioException("TRANSICAO_STATUS_INVALIDA",
                    "Não é possível alterar o pedido de " + status + " para " + novo + ".");
        }
        StatusPedido anterior = status;
        status = novo;
        historico.add(new PedidoStatusHistorico(this, anterior, novo, usuarioId, OffsetDateTime.now()));
    }

    public void cancelar(String motivo, Long usuarioId) {
        mudarStatus(StatusPedido.CANCELADO, usuarioId);
        motivoCancelamento = motivo;
    }

    public boolean pertenceAo(Long clienteId) {
        return this.clienteId != null && this.clienteId.equals(clienteId);
    }

    public List<ItemPedido> getItens() {
        return Collections.unmodifiableList(itens);
    }

    public List<PedidoStatusHistorico> getHistorico() {
        return Collections.unmodifiableList(historico);
    }

    private void recalcular() {
        subtotal = itens.stream().map(ItemPedido::getSubtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        total = subtotal.subtract(desconto);
    }

    @PreUpdate
    void aoAtualizar() {
        atualizadoEm = OffsetDateTime.now();
    }
}
