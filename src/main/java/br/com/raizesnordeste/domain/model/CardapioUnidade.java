package br.com.raizesnordeste.domain.model;

import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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

import java.math.BigDecimal;

/** Item do cardápio de uma unidade, com preço local. */
@Entity
@Table(name = "cardapio_unidade")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CardapioUnidade {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "unidade_id", nullable = false)
    private Unidade unidade;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "produto_id", nullable = false)
    private Produto produto;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal preco;

    @Column(nullable = false)
    private boolean ativo = true;

    public static CardapioUnidade incluir(Unidade unidade, Produto produto, BigDecimal preco) {
        if (!unidade.podeOferecer(produto)) {
            throw new RegraNegocioException("PRODUTO_INCOMPATIVEL_COM_UNIDADE",
                    "O produto exige cozinha completa e a unidade opera com cozinha reduzida.");
        }
        CardapioUnidade item = new CardapioUnidade();
        item.unidade = unidade;
        item.produto = produto;
        item.preco = preco;
        return item;
    }

    public void atualizar(BigDecimal preco, boolean ativo) {
        this.preco = preco;
        this.ativo = ativo;
    }

    public void remover() {
        this.ativo = false;
    }
}
