package br.com.raizesnordeste.domain.model;

public enum StatusPagamento {
    PENDENTE, APROVADO, RECUSADO, ERRO, ESTORNADO;

    /** Resultado definitivo: repetir a mesma Idempotency-Key devolve este resultado sem chamar o gateway. */
    public boolean definitivo() {
        return this == APROVADO || this == RECUSADO || this == ESTORNADO;
    }
}
