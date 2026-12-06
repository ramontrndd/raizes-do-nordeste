package br.com.raizesnordeste.api.unidade;

import br.com.raizesnordeste.application.catalogo.UnidadeService.DadosUnidade;
import br.com.raizesnordeste.domain.model.Regiao;
import br.com.raizesnordeste.domain.model.TipoCozinha;
import br.com.raizesnordeste.domain.model.Unidade;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalTime;

public final class UnidadeDtos {

    private UnidadeDtos() {
    }

    public record UnidadeRequest(
            @NotBlank @Size(max = 120) @Schema(example = "Raízes Salvador - Barra") String nome,
            @NotBlank @Size(max = 80) @Schema(example = "Salvador") String cidade,
            @NotBlank @Pattern(regexp = "^[A-Za-z]{2}$", message = "Deve ter 2 letras") @Schema(example = "BA") String uf,
            @NotNull Regiao regiao,
            @NotNull TipoCozinha tipoCozinha,
            @NotNull @Schema(type = "string", example = "07:00") LocalTime horarioAbertura,
            @NotNull @Schema(type = "string", example = "22:00") LocalTime horarioFechamento) {

        public DadosUnidade dados() {
            return new DadosUnidade(nome, cidade, uf, regiao, tipoCozinha, horarioAbertura, horarioFechamento);
        }
    }

    public record UnidadeResponse(Long id, String nome, String cidade, String uf, Regiao regiao, TipoCozinha tipoCozinha,
                                  LocalTime horarioAbertura, LocalTime horarioFechamento, boolean ativa) {

        public static UnidadeResponse de(Unidade u) {
            return new UnidadeResponse(u.getId(), u.getNome(), u.getCidade(), u.getUf(), u.getRegiao(),
                    u.getTipoCozinha(), u.getHorarioAbertura(), u.getHorarioFechamento(), u.isAtiva());
        }
    }
}
