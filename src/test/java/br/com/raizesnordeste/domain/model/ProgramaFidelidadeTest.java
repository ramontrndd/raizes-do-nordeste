package br.com.raizesnordeste.domain.model;

import br.com.raizesnordeste.domain.exception.ValidacaoException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProgramaFidelidadeTest {

    @Test
    @DisplayName("1 ponto por real pago, desprezando centavos")
    void pontosGanhos() {
        assertThat(ProgramaFidelidade.pontosGanhos(new BigDecimal("114.50"))).isEqualTo(114);
        assertThat(ProgramaFidelidade.pontosGanhos(new BigDecimal("0.99"))).isZero();
    }

    @Test
    @DisplayName("Cada 100 pontos valem R$ 5,00")
    void desconto() {
        assertThat(ProgramaFidelidade.descontoPara(200, new BigDecimal("40.00"))).isEqualByComparingTo("10.00");
        assertThat(ProgramaFidelidade.valorEmReais(199)).isEqualByComparingTo("5.00");
    }

    @Test
    @DisplayName("Resgate fora do múltiplo de 100 ou acima de 50% do pedido é rejeitado")
    void limites() {
        assertThatThrownBy(() -> ProgramaFidelidade.descontoPara(150, new BigDecimal("100.00")))
                .isInstanceOf(ValidacaoException.class);
        assertThatThrownBy(() -> ProgramaFidelidade.descontoPara(300, new BigDecimal("29.90")))
                .isInstanceOf(ValidacaoException.class);
        assertThat(ProgramaFidelidade.descontoPara(300, new BigDecimal("30.00"))).isEqualByComparingTo("15.00");
    }
}
