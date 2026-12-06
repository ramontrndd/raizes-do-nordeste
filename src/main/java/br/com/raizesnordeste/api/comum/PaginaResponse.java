package br.com.raizesnordeste.api.comum;

import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/** Envelope padrão das listagens paginadas. page começa em 1. */
public record PaginaResponse<T>(List<T> itens, int page, int limit, long totalItens, int totalPaginas) {

    public static <E, T> PaginaResponse<T> de(Page<E> pagina, Function<E, T> conversor) {
        return new PaginaResponse<>(pagina.getContent().stream().map(conversor).toList(),
                pagina.getNumber() + 1, pagina.getSize(), pagina.getTotalElements(), pagina.getTotalPages());
    }
}
