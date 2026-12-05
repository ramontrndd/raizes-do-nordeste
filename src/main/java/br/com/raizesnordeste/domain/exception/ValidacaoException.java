package br.com.raizesnordeste.domain.exception;

import lombok.Getter;

/** Dado válido no formato, mas inconsistente com as regras do domínio (HTTP 422). */
@Getter
public class ValidacaoException extends RuntimeException {

    private final String campo;

    public ValidacaoException(String campo, String mensagem) {
        super(mensagem);
        this.campo = campo;
    }
}
