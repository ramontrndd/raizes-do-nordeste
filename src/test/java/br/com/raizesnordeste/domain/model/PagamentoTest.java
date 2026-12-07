package br.com.raizesnordeste.domain.model;

import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PagamentoTest {

    private Pagamento pagamento;

    @BeforeEach
    void setUp() {
        Unidade unidade = Unidade.criar("Recife", "Recife", "PE", Regiao.NORDESTE, TipoCozinha.COMPLETA,
                LocalTime.of(6, 0), LocalTime.of(22, 0));
        Pedido pedido = Pedido.abrir(unidade, 6L, 6L, CanalPedido.APP, FormaPagamento.PIX);
        pedido.adicionarItem(Produto.criar("Café", null, CategoriaProduto.CAFE, false, null, null), 2, new BigDecimal("5.90"));
        pagamento = Pagamento.iniciar(pedido, "chave");
    }

    @Test
    @DisplayName("Tentativa nasce pendente com o valor e a forma do pedido")
    void iniciar() {
        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.PENDENTE);
        assertThat(pagamento.getValor()).isEqualByComparingTo("11.80");
        assertThat(pagamento.getFormaPagamento()).isEqualTo(FormaPagamento.PIX);
    }

    @Test
    @DisplayName("Tentativa com erro pode ser refeita; resultado definitivo não muda")
    void erroPermiteNovaTentativa() {
        pagamento.falhar("timeout");
        pagamento.aprovar("T1", "ok", "{}");
        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.APROVADO);
        assertThatThrownBy(() -> pagamento.recusar("T2", "x", "{}"))
                .isInstanceOf(RegraNegocioException.class)
                .extracting("codigo").isEqualTo("PAGAMENTO_JA_PROCESSADO");
    }

    @Test
    @DisplayName("Só pagamento aprovado pode ser estornado")
    void estorno() {
        assertThatThrownBy(() -> pagamento.estornar("x")).isInstanceOf(RegraNegocioException.class);
        pagamento.aprovar("T1", "ok", "{}");
        pagamento.estornar("Estorno realizado.");
        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.ESTORNADO);
    }
}
