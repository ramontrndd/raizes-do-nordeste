package br.com.raizesnordeste.api.auditoria;

import br.com.raizesnordeste.api.comum.ExemplosErro;
import br.com.raizesnordeste.api.comum.PaginaResponse;
import br.com.raizesnordeste.api.comum.Paginacao;
import br.com.raizesnordeste.api.erro.ErroResponse;
import br.com.raizesnordeste.application.auditoria.ConsultaAuditoriaService;
import br.com.raizesnordeste.application.auditoria.ConsultaAuditoriaService.Filtro;
import br.com.raizesnordeste.domain.model.AuditoriaLog;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.OffsetDateTime;

@RestController
@RequestMapping("/auditoria")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Auditoria")
public class AuditoriaController {

    public record RegistroResponse(Long id, Long usuarioId, String acao, String entidade, String entidadeId,
                                   @Schema(description = "Detalhes da ação em JSON") JsonNode detalhes,
                                   String ipOrigem, String requestId, OffsetDateTime criadoEm) {
    }

    private final ConsultaAuditoriaService service;
    private final ObjectMapper objectMapper;

    @GetMapping
    @Operation(summary = "Consulta a trilha de auditoria (paginado, mais recentes primeiro)",
            description = "Somente ADMIN. Registra criação e cancelamento de pedidos, mudanças de status, pagamentos e "
                    + "estornos, movimentações de estoque, consentimentos, anonimizações e acesso a dados pessoais. "
                    + "Os registros não podem ser alterados nem excluídos (bloqueio no banco).")
    @ApiResponse(responseCode = "200", description = "Página de registros",
            content = @Content(examples = @ExampleObject(value = """
                    {"itens":[{"id":12,"usuarioId":3,"acao":"PEDIDO_CANCELADO","entidade":"PEDIDO","entidadeId":"5",
                     "detalhes":{"statusAnterior":"PAGO","motivo":"Cliente desistiu"},"ipOrigem":"127.0.0.1",
                     "requestId":"3f1c2a9e-5b7d-4c1e-9a2b-8d6f0e4c7a11","criadoEm":"2026-12-07T12:00:00Z"}],
                     "page":1,"limit":20,"totalItens":1,"totalPaginas":1}""")))
    @ApiResponse(responseCode = "401", description = "Sem token",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.NAO_AUTENTICADO)))
    @ApiResponse(responseCode = "403", description = "Perfil diferente de ADMIN",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.ACESSO_NEGADO)))
    @ApiResponse(responseCode = "422", description = "Período invertido ou paginação inválida",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public PaginaResponse<RegistroResponse> consultar(
            @Parameter(example = "PEDIDO_CANCELADO") @RequestParam(required = false) String acao,
            @Parameter(example = "PEDIDO") @RequestParam(required = false) String entidade,
            @RequestParam(required = false) String entidadeId,
            @RequestParam(required = false) Long usuarioId,
            @Parameter(example = "2026-12-01") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
            @Parameter(example = "2026-12-31") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int limit) {
        var pagina = service.consultar(new Filtro(acao, entidade, entidadeId, usuarioId, de, ate),
                Paginacao.de(page, limit, Sort.by(Sort.Direction.DESC, "criadoEm", "id")));
        return PaginaResponse.de(pagina, this::converter);
    }

    private RegistroResponse converter(AuditoriaLog a) {
        JsonNode detalhes = a.getDetalhes() == null ? null : objectMapper.readTree(a.getDetalhes());
        return new RegistroResponse(a.getId(), a.getUsuarioId(), a.getAcao(), a.getEntidade(), a.getEntidadeId(),
                detalhes, a.getIpOrigem(), a.getRequestId(), a.getCriadoEm());
    }
}
