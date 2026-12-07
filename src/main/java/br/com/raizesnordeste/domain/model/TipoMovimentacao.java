package br.com.raizesnordeste.domain.model;

public enum TipoMovimentacao {
    ENTRADA, SAIDA, AJUSTE, VENDA, ESTORNO_VENDA;

    /** Tipos que o gerente pode lançar manualmente. VENDA e ESTORNO_VENDA são gerados pelos pedidos. */
    public boolean manual() {
        return this == ENTRADA || this == SAIDA || this == AJUSTE;
    }
}
