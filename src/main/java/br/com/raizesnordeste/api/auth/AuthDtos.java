package br.com.raizesnordeste.api.auth;

import br.com.raizesnordeste.domain.model.Perfil;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @Schema(example = "maria@cliente.example")
            @NotBlank(message = "Obrigatório") @Email(message = "E-mail inválido") String email,
            @Schema(example = "Senha@123")
            @NotBlank(message = "Obrigatório") String senha) {
    }

    public record LoginResponse(
            String accessToken,
            @Schema(example = "Bearer") String tokenType,
            @Schema(example = "3600") long expiresIn,
            UsuarioResumo usuario) {
    }

    public record UsuarioResumo(
            @Schema(example = "6") Long id,
            @Schema(example = "Maria Cliente") String nome,
            @Schema(example = "CLIENTE") Perfil perfil) {
    }
}
