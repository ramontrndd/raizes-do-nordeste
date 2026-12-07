package br.com.raizesnordeste.domain.model;

import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import br.com.raizesnordeste.domain.exception.ValidacaoException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EstoqueTest {

    private Estoque estoque;

    @BeforeEach
    void setUp() {
        Unidade unidade = Unidade.criar("Teste", "Recife", "PE", Regiao.NORDESTE, TipoCozinha.COMPLETA,
                LocalTime.of(7, 0), LocalTime.of(22, 0));
        Produto produto = Produto.criar("Bolo de Macaxeira", null, CategoriaProduto.BOLO, false, null, null);
        estoque = Estoque.vazio(unidade, produto);
        estoque.registrarEntrada(10, 1L, "Carga inicial");
    }

    @Test
    @DisplayName("Entrada soma ao saldo e gera movimentação positiva")
    void entrada() {
        MovimentacaoEstoque m = estoque.registrarEntrada(5, 1L, "Fornecedor");
        assertThat(estoque.getQuantidade()).isEqualTo(15);
        assertThat(m.getTipo()).isEqualTo(TipoMovimentacao.ENTRADA);
        assertThat(m.getQuantidade()).isEqualTo(5);
    }

    @Test
    @DisplayName("Saída gera movimentação negativa")
    void saida() {
        MovimentacaoEstoque m = estoque.registrarSaida(4, 1L, "Perda");
        assertThat(estoque.getQuantidade()).isEqualTo(6);
        assertThat(m.getQuantidade()).isEqualTo(-4);
    }

    @Test
    @DisplayName("Saída maior que o saldo lança ESTOQUE_INSUFICIENTE e não altera o saldo")
    void saidaSemSaldo() {
        assertThatThrownBy(() -> estoque.registrarSaida(11, 1L, "Perda"))
                .isInstanceOf(RegraNegocioException.class)
                .extracting("codigo").isEqualTo("ESTOQUE_INSUFICIENTE");
        assertThat(estoque.getQuantidade()).isEqualTo(10);
    }

    @Test
    @DisplayName("Ajuste registra a diferença entre o saldo contado e o atual")
    void ajuste() {
        MovimentacaoEstoque m = estoque.ajustarPara(7, 1L, "Inventário");
        assertThat(estoque.getQuantidade()).isEqualTo(7);
        assertThat(m.getQuantidade()).isEqualTo(-3);
    }

    @Test
    @DisplayName("Ajuste para o mesmo saldo e quantidade zero são rejeitados")
    void validacoes() {
        assertThatThrownBy(() -> estoque.ajustarPara(10, 1L, "Inventário")).isInstanceOf(ValidacaoException.class);
        assertThatThrownBy(() -> estoque.registrarEntrada(0, 1L, "x")).isInstanceOf(ValidacaoException.class);
    }

    @Test
    @DisplayName("Venda baixa o saldo e o estorno devolve")
    void vendaEEstorno() {
        estoque.baixarPorVenda(3, 99L);
        MovimentacaoEstoque estorno = estoque.estornarVenda(3, 99L);
        assertThat(estoque.getQuantidade()).isEqualTo(10);
        assertThat(estorno.getPedidoId()).isEqualTo(99L);
        assertThat(estorno.getTipo()).isEqualTo(TipoMovimentacao.ESTORNO_VENDA);
    }
}
