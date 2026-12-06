package br.com.raizesnordeste.api.comum;

import br.com.raizesnordeste.domain.exception.ValidacaoException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/** Converte ?page=&limit= (page a partir de 1, limit até 100) em Pageable. */
public final class Paginacao {

    public static final int LIMITE_MAXIMO = 100;

    private Paginacao() {
    }

    public static Pageable de(int page, int limit, Sort ordem) {
        if (page < 1) {
            throw new ValidacaoException("page", "Deve ser maior ou igual a 1.");
        }
        if (limit < 1 || limit > LIMITE_MAXIMO) {
            throw new ValidacaoException("limit", "Deve estar entre 1 e " + LIMITE_MAXIMO + ".");
        }
        return PageRequest.of(page - 1, limit, ordem);
    }
}
