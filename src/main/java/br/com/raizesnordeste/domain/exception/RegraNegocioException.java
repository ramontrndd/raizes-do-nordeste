package br.com.raizesnordeste.domain.exception;

import lombok.Getter;

/** Violação de regra de negócio (HTTP 409). O código identifica o erro no contrato da API. */
@Getter
public class RegraNegocioException extends RuntimeException {

    private final String codigo;

    public RegraNegocioException(String codigo, String mensagem) {
        super(mensagem);
        this.codigo = codigo;
    }
}
