package br.com.raizesnordeste.domain.model;

import br.com.raizesnordeste.domain.exception.RegraNegocioException;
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
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnTransformer;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Tentativa de pagamento junto ao gateway externo. Um pedido pode ter várias tentativas, mas só uma aprovada. */
@Entity
@Table(name = "pagamento")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Pagamento {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "pedido_id", nullable = false)
    private Pedido pedido;

    @Column(name = "idempotency_key", nullable = false, length = 80, unique = true)
    private String idempotencyKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 15)
    private StatusPagamento status;

    @Enumerated(EnumType.STRING)
    @Column(name = "forma_pagamento", nullable = false, length = 20)
    private FormaPagamento formaPagamento;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal valor;

    @Column(name = "transacao_externa_id", length = 80)
    private String transacaoExternaId;

    @Column(length = 255)
    private String mensagem;

    @ColumnTransformer(read = "payload_resposta::text", write = "?::jsonb")
    @Column(name = "payload_resposta", columnDefinition = "jsonb")
    private String payloadResposta;

    @Column(name = "criado_em", nullable = false, updatable = false)
    private OffsetDateTime criadoEm;

    @Column(name = "atualizado_em", nullable = false)
    private OffsetDateTime atualizadoEm;

    public static Pagamento iniciar(Pedido pedido, String idempotencyKey) {
        Pagamento p = new Pagamento();
        p.pedido = pedido;
        p.idempotencyKey = idempotencyKey;
        p.formaPagamento = pedido.getFormaPagamento();
        p.valor = pedido.getTotal();
        p.status = StatusPagamento.PENDENTE;
        return p;
    }

    public void aprovar(String transacaoExternaId, String mensagem, String payload) {
        registrar(StatusPagamento.APROVADO, transacaoExternaId, mensagem, payload);
    }

    public void recusar(String transacaoExternaId, String mensagem, String payload) {
        registrar(StatusPagamento.RECUSADO, transacaoExternaId, mensagem, payload);
    }

    public void falhar(String mensagem) {
        registrar(StatusPagamento.ERRO, null, mensagem, null);
    }

    public void estornar(String mensagem) {
        if (status != StatusPagamento.APROVADO) {
            throw new RegraNegocioException("ESTORNO_NAO_PERMITIDO", "Só um pagamento aprovado pode ser estornado.");
        }
        status = StatusPagamento.ESTORNADO;
        this.mensagem = mensagem;
    }

    private void registrar(StatusPagamento novo, String transacao, String mensagem, String payload) {
        if (status.definitivo()) {
            throw new RegraNegocioException("PAGAMENTO_JA_PROCESSADO", "Este pagamento já foi processado.");
        }
        status = novo;
        transacaoExternaId = transacao;
        this.mensagem = mensagem;
        payloadResposta = payload;
    }

    @PrePersist
    void aoCriar() {
        criadoEm = OffsetDateTime.now();
        atualizadoEm = criadoEm;
    }

    @PreUpdate
    void aoAtualizar() {
        atualizadoEm = OffsetDateTime.now();
    }
}
