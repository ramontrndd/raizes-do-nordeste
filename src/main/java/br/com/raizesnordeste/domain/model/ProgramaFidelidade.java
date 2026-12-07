package br.com.raizesnordeste.domain.model;

import br.com.raizesnordeste.domain.exception.ValidacaoException;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Regras do programa: 1 ponto por real pago; cada 100 pontos valem R$ 5,00, limitado a 50% do pedido. */
public final class ProgramaFidelidade {

    public static final int PONTOS_POR_RESGATE = 100;
    public static final BigDecimal VALOR_POR_RESGATE = new BigDecimal("5.00");
    public static final BigDecimal LIMITE_DESCONTO = new BigDecimal("0.50");

    private ProgramaFidelidade() {
    }

    /** Pontos ganhos sobre o valor efetivamente pago (centavos são desprezados). */
    public static int pontosGanhos(BigDecimal valorPago) {
        return valorPago.setScale(0, RoundingMode.DOWN).intValueExact();
    }

    public static BigDecimal valorEmReais(long pontos) {
        return VALOR_POR_RESGATE.multiply(BigDecimal.valueOf(pontos / PONTOS_POR_RESGATE));
    }

    /** Valida a quantidade de pontos e devolve o desconto correspondente. */
    public static BigDecimal descontoPara(int pontos, BigDecimal subtotal) {
        if (pontos <= 0 || pontos % PONTOS_POR_RESGATE != 0) {
            throw new ValidacaoException("pontosResgatar", "Informe múltiplos de " + PONTOS_POR_RESGATE + " pontos.");
        }
        BigDecimal desconto = valorEmReais(pontos);
        if (desconto.compareTo(subtotal.multiply(LIMITE_DESCONTO)) > 0) {
            throw new ValidacaoException("pontosResgatar", "O desconto não pode passar de 50% do valor do pedido.");
        }
        return desconto;
    }
}
