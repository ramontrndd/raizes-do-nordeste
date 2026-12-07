package br.com.raizesnordeste.domain.model;

import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import br.com.raizesnordeste.domain.exception.ValidacaoException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/** Saldo de um produto em uma unidade. A versão evita perda de atualização em acessos simultâneos. */
@Entity
@Table(name = "estoque")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Estoque {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_id", nullable = false)
    private Unidade unidade;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    @Column(nullable = false)
    private int quantidade;

    @Version
    @Column(nullable = false)
    private long versao;

    @Column(name = "atualizado_em", nullable = false)
    private OffsetDateTime atualizadoEm;

    public static Estoque vazio(Unidade unidade, Produto produto) {
        Estoque e = new Estoque();
        e.unidade = unidade;
        e.produto = produto;
        return e;
    }

    public boolean disponivel() {
        return quantidade > 0;
    }

    public MovimentacaoEstoque registrarEntrada(int qtd, Long usuarioId, String motivo) {
        exigirPositiva(qtd);
        return movimentar(TipoMovimentacao.ENTRADA, qtd, usuarioId, null, motivo);
    }

    public MovimentacaoEstoque registrarSaida(int qtd, Long usuarioId, String motivo) {
        exigirPositiva(qtd);
        exigirSaldo(qtd);
        return movimentar(TipoMovimentacao.SAIDA, -qtd, usuarioId, null, motivo);
    }

    /** Ajuste de inventário: informa o saldo contado e registra a diferença. */
    public MovimentacaoEstoque ajustarPara(int novoSaldo, Long usuarioId, String motivo) {
        if (novoSaldo < 0) {
            throw new ValidacaoException("quantidade", "O saldo não pode ser negativo.");
        }
        if (novoSaldo == quantidade) {
            throw new ValidacaoException("quantidade", "O saldo informado é igual ao atual.");
        }
        return movimentar(TipoMovimentacao.AJUSTE, novoSaldo - quantidade, usuarioId, null, motivo);
    }

    public MovimentacaoEstoque baixarPorVenda(int qtd, Long pedidoId) {
        exigirPositiva(qtd);
        exigirSaldo(qtd);
        return movimentar(TipoMovimentacao.VENDA, -qtd, null, pedidoId, null);
    }

    public MovimentacaoEstoque estornarVenda(int qtd, Long pedidoId) {
        exigirPositiva(qtd);
        return movimentar(TipoMovimentacao.ESTORNO_VENDA, qtd, null, pedidoId, "Cancelamento do pedido");
    }

    private MovimentacaoEstoque movimentar(TipoMovimentacao tipo, int delta, Long usuarioId, Long pedidoId, String motivo) {
        quantidade += delta;
        return MovimentacaoEstoque.de(this, tipo, delta, usuarioId, pedidoId, motivo);
    }

    private void exigirPositiva(int qtd) {
        if (qtd <= 0) {
            throw new ValidacaoException("quantidade", "Deve ser maior que zero.");
        }
    }

    private void exigirSaldo(int qtd) {
        if (qtd > quantidade) {
            throw new RegraNegocioException("ESTOQUE_INSUFICIENTE",
                    "Estoque insuficiente para " + produto.getNome() + ". Disponível: " + quantidade + ".");
        }
    }

    @PrePersist
    @PreUpdate
    void aoSalvar() {
        atualizadoEm = OffsetDateTime.now();
    }
}
