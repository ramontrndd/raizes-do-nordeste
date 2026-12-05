package br.com.raizesnordeste.api.erro;

import br.com.raizesnordeste.infrastructure.web.RequestIdFilter;
import io.swagger.v3.oas.annotations.media.Schema;
import org.slf4j.MDC;

import java.time.Instant;
import java.util.List;

@Schema(description = "Formato padrão de erro da API")
public record ErroResponse(
        @Schema(example = "ESTOQUE_INSUFICIENTE") String error,
        @Schema(example = "Não há quantidade suficiente para um ou mais itens.") String message,
        List<DetalheErro> details,
        Instant timestamp,
        @Schema(example = "/pedidos") String path,
        @Schema(example = "3f1c2a9e-5b7d-4c1e-9a2b-8d6f0e4c7a11") String requestId) {

    public record DetalheErro(
            @Schema(example = "itens[0].quantidade") String field,
            @Schema(example = "Disponível: 1") String issue) {
    }

    public static ErroResponse of(String error, String message, List<DetalheErro> details, String path) {
        return new ErroResponse(error, message, details == null ? List.of() : details,
                Instant.now(), path, MDC.get(RequestIdFilter.MDC_KEY));
    }
}
