package br.com.raizesnordeste.domain.model;

import br.com.raizesnordeste.domain.exception.RegraNegocioException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PedidoTest {

    private Unidade unidade;
    private Produto tapioca;
    private Produto cafe;

    @BeforeEach
    void setUp() {
        unidade = Unidade.criar("Recife", "Recife", "PE", Regiao.NORDESTE, TipoCozinha.COMPLETA,
                LocalTime.of(6, 0), LocalTime.of(22, 0));
        tapioca = produto(1L, "Tapioca");
        cafe = produto(2L, "Café");
    }

    @Test
    @DisplayName("Pedido nasce aguardando pagamento com o primeiro registro no histórico")
    void abrir() {
        Pedido p = Pedido.abrir(unidade, 6L, 6L, CanalPedido.APP, FormaPagamento.PIX);
        assertThat(p.getStatus()).isEqualTo(StatusPedido.AGUARDANDO_PAGAMENTO);
        assertThat(p.getHistorico()).hasSize(1);
        assertThat(p.getHistorico().getFirst().getStatusAnterior()).isNull();
    }

    @Test
    @DisplayName("Total é calculado pelos itens e produto repetido soma na mesma linha")
    void total() {
        Pedido p = Pedido.abrir(unidade, 6L, 6L, CanalPedido.APP, FormaPagamento.PIX);
        p.adicionarItem(tapioca, 2, new BigDecimal("22.90"));
        p.adicionarItem(cafe, 1, new BigDecimal("5.90"));
        p.adicionarItem(tapioca, 1, new BigDecimal("22.90"));

        assertThat(p.getItens()).hasSize(2);
        assertThat(p.getItens().getFirst().getQuantidade()).isEqualTo(3);
        assertThat(p.getSubtotal()).isEqualByComparingTo("74.60");
        assertThat(p.getTotal()).isEqualByComparingTo("74.60");
    }

    @Test
    @DisplayName("Fluxo completo de status grava cada transição no histórico")
    void fluxoCompleto() {
        Pedido p = Pedido.abrir(unidade, 6L, 6L, CanalPedido.TOTEM, FormaPagamento.MOCK);
        p.mudarStatus(StatusPedido.PAGO, null);
        p.mudarStatus(StatusPedido.EM_PREPARO, 4L);
        p.mudarStatus(StatusPedido.PRONTO, 4L);
        p.mudarStatus(StatusPedido.ENTREGUE, 3L);
        assertThat(p.getHistorico()).extracting(PedidoStatusHistorico::getStatusNovo).containsExactly(
                StatusPedido.AGUARDANDO_PAGAMENTO, StatusPedido.PAGO, StatusPedido.EM_PREPARO,
                StatusPedido.PRONTO, StatusPedido.ENTREGUE);
    }

    @ParameterizedTest(name = "{0} -> {1} é inválida")
    @CsvSource({
            "AGUARDANDO_PAGAMENTO, EM_PREPARO",
            "AGUARDANDO_PAGAMENTO, ENTREGUE",
            "PAGO, PRONTO",
            "EM_PREPARO, CANCELADO",
            "ENTREGUE, CANCELADO",
            "CANCELADO, PAGO"
    })
    @DisplayName("Transições fora do fluxo são rejeitadas")
    void transicoesInvalidas(StatusPedido de, StatusPedido para) {
        assertThat(de.podeIrPara(para)).isFalse();
    }

    @Test
    @DisplayName("Pular etapa lança TRANSICAO_STATUS_INVALIDA sem alterar o status")
    void pularEtapa() {
        Pedido p = Pedido.abrir(unidade, 6L, 6L, CanalPedido.APP, FormaPagamento.PIX);
        assertThatThrownBy(() -> p.mudarStatus(StatusPedido.PRONTO, 4L))
                .isInstanceOf(RegraNegocioException.class)
                .extracting("codigo").isEqualTo("TRANSICAO_STATUS_INVALIDA");
        assertThat(p.getStatus()).isEqualTo(StatusPedido.AGUARDANDO_PAGAMENTO);
    }

    @Test
    @DisplayName("Cancelamento guarda o motivo")
    void cancelar() {
        Pedido p = Pedido.abrir(unidade, 6L, 6L, CanalPedido.WEB, FormaPagamento.PIX);
        p.cancelar("Desistência", 6L);
        assertThat(p.getStatus()).isEqualTo(StatusPedido.CANCELADO);
        assertThat(p.getMotivoCancelamento()).isEqualTo("Desistência");
    }

    @Test
    @DisplayName("Unidade aceita pedidos só dentro do horário de funcionamento")
    void horarioFuncionamento() {
        assertThat(unidade.estaAbertaEm(LocalTime.of(6, 0))).isTrue();
        assertThat(unidade.estaAbertaEm(LocalTime.of(21, 59))).isTrue();
        assertThat(unidade.estaAbertaEm(LocalTime.of(22, 0))).isFalse();
        assertThat(unidade.estaAbertaEm(LocalTime.of(5, 30))).isFalse();
    }

    private Produto produto(Long id, String nome) {
        Produto p = Produto.criar(nome, null, CategoriaProduto.TAPIOCA, false, null, null);
        ReflectionTestUtils.setField(p, "id", id);
        return p;
    }
}
