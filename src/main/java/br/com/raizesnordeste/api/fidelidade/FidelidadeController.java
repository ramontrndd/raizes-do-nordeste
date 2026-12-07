package br.com.raizesnordeste.api.fidelidade;

import br.com.raizesnordeste.api.comum.PaginaResponse;
import br.com.raizesnordeste.api.comum.Paginacao;
import br.com.raizesnordeste.application.fidelidade.FidelidadeService;
import br.com.raizesnordeste.application.fidelidade.FidelidadeService.Saldo;
import br.com.raizesnordeste.domain.model.FidelidadeMovimento;
import br.com.raizesnordeste.domain.model.TipoMovimentoFidelidade;
import br.com.raizesnordeste.infrastructure.security.UsuarioAutenticado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@RestController
@RequestMapping("/fidelidade")
@RequiredArgsConstructor
@PreAuthorize("hasRole('CLIENTE')")
@Tag(name = "Fidelidade")
public class FidelidadeController {

    public record SaldoResponse(long pontos,
                                @Schema(description = "Desconto disponível (100 pontos = R$ 5,00)") BigDecimal valorEmReais,
                                @Schema(description = "Consentimento FIDELIDADE vigente") boolean participante) {
    }

    public record MovimentoResponse(Long id, TipoMovimentoFidelidade tipo, int pontos, Long pedidoId, OffsetDateTime criadoEm) {

        static MovimentoResponse de(FidelidadeMovimento m) {
            return new MovimentoResponse(m.getId(), m.getTipo(), m.getPontos(), m.getPedidoId(), m.getCriadoEm());
        }
    }

    private final FidelidadeService fidelidadeService;

    @GetMapping("/saldo")
    @Operation(summary = "Saldo de pontos do cliente logado",
            description = "1 ponto por real pago, creditado na aprovação do pagamento e só com consentimento vigente.")
    @ApiResponse(responseCode = "200", description = "Saldo")
    @ApiResponse(responseCode = "403", description = "Perfil diferente de CLIENTE")
    public SaldoResponse saldo(@AuthenticationPrincipal Jwt jwt) {
        Saldo saldo = fidelidadeService.saldo(UsuarioAutenticado.de(jwt).id());
        return new SaldoResponse(saldo.pontos(), saldo.valorEmReais(), saldo.participante());
    }

    @GetMapping("/extrato")
    @Operation(summary = "Extrato de pontos (paginado, mais recentes primeiro)")
    @ApiResponse(responseCode = "200", description = "Lançamentos de crédito, resgate e estorno")
    public PaginaResponse<MovimentoResponse> extrato(@RequestParam(defaultValue = "1") int page,
                                                     @RequestParam(defaultValue = "20") int limit,
                                                     @AuthenticationPrincipal Jwt jwt) {
        return PaginaResponse.de(fidelidadeService.extrato(UsuarioAutenticado.de(jwt).id(),
                Paginacao.de(page, limit, Sort.unsorted())), MovimentoResponse::de);
    }
}
