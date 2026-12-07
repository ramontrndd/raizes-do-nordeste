package br.com.raizesnordeste.api.usuario;

import br.com.raizesnordeste.domain.model.Consentimento;
import br.com.raizesnordeste.domain.model.FinalidadeConsentimento;
import br.com.raizesnordeste.domain.model.Perfil;
import br.com.raizesnordeste.domain.model.Usuario;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.time.OffsetDateTime;

public final class UsuarioDtos {

    private UsuarioDtos() {
    }

    public record CadastroClienteRequest(
            @Schema(example = "Ana Souza")
            @NotBlank(message = "Obrigatório") @Size(max = 120, message = "Máximo de 120 caracteres") String nome,

            @Schema(example = "ana@cliente.example")
            @NotBlank(message = "Obrigatório") @Email(message = "E-mail inválido")
            @Size(max = 160, message = "Máximo de 160 caracteres") String email,

            @Schema(example = "Senha@123", description = "Mínimo de 8 caracteres, com letras e números")
            @NotBlank(message = "Obrigatório")
            @Pattern(regexp = "^(?=.*[A-Za-z])(?=.*\\d).{8,72}$", message = "Mínimo de 8 caracteres, com letras e números")
            String senha,

            @Schema(example = "81988887777", description = "Opcional. Apenas números (DDD + número)")
            @Pattern(regexp = "^\\d{10,11}$", message = "Informe DDD + número, apenas dígitos") String telefone,

            @Schema(example = "1995-03-20", description = "Opcional. Exige consentimentoFidelidade = true")
            @Past(message = "Deve ser uma data no passado") LocalDate dataNascimento,

            @Schema(example = "true", description = "Opcional (padrão false). Consentimento para o programa de fidelidade (LGPD)")
            Boolean consentimentoFidelidade) {

        public boolean consentiuFidelidade() {
            return Boolean.TRUE.equals(consentimentoFidelidade);
        }
    }

    @Schema(description = "Dados do usuário. Nunca inclui a senha ou o hash da senha.")
    public record UsuarioResponse(
            @Schema(example = "8") Long id,
            @Schema(example = "Ana Souza") String nome,
            @Schema(example = "ana@cliente.example") String email,
            @Schema(example = "81988887777") String telefone,
            @Schema(example = "1995-03-20") LocalDate dataNascimento,
            @Schema(example = "CLIENTE") Perfil perfil,
            @Schema(example = "1") Long unidadeId,
            @Schema(example = "true") boolean consentimentoFidelidade,
            OffsetDateTime criadoEm) {

        public static UsuarioResponse de(Usuario u, boolean consentimentoFidelidade) {
            return new UsuarioResponse(u.getId(), u.getNome(), u.getEmail(), u.getTelefone(), u.getDataNascimento(),
                    u.getPerfil(), u.getUnidade() == null ? null : u.getUnidade().getId(),
                    consentimentoFidelidade, u.getCriadoEm());
        }
    }

    public record ConsentimentoRequest(
            @NotNull(message = "Obrigatório") @Schema(example = "FIDELIDADE") FinalidadeConsentimento finalidade,
            @NotNull(message = "Obrigatório") @Schema(description = "true concede, false revoga", example = "false")
            Boolean concedido) {
    }

    public record ConsentimentoResponse(FinalidadeConsentimento finalidade, boolean concedido, String versaoTermo,
                                        OffsetDateTime registradoEm) {

        public static ConsentimentoResponse de(Consentimento c) {
            return new ConsentimentoResponse(c.getFinalidade(), c.isConcedido(), c.getVersaoTermo(), c.getRegistradoEm());
        }
    }
}
