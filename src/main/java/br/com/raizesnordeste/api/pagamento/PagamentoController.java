package br.com.raizesnordeste.api.pagamento;

import br.com.raizesnordeste.api.erro.ErroResponse;
import br.com.raizesnordeste.api.pagamento.PagamentoDtos.PagamentoRequest;
import br.com.raizesnordeste.api.pagamento.PagamentoDtos.PagamentoResponse;
import br.com.raizesnordeste.application.pagamento.PagamentoService;
import br.com.raizesnordeste.application.pagamento.PagamentoService.Resultado;
import br.com.raizesnordeste.domain.exception.ValidacaoException;
import br.com.raizesnordeste.domain.model.StatusPagamento;
import br.com.raizesnordeste.infrastructure.security.UsuarioAutenticado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/pedidos/{pedidoId}/pagamentos")
@RequiredArgsConstructor
@Tag(name = "Pagamentos")
public class PagamentoController {

    public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
    public static final String REPLAY = "Idempotent-Replayed";

    private final PagamentoService pagamentoService;

    @PostMapping
    @PreAuthorize("hasAnyRole('CLIENTE', 'ATENDENTE', 'GERENTE', 'ADMIN')")
    @Operation(summary = "Solicita o pagamento do pedido ao gateway (mock)",
            description = """
                    Header Idempotency-Key obrigatório (até 80 caracteres, ex.: um UUID gerado pelo canal).
                    - Aprovado: pagamento APROVADO e pedido passa a PAGO (201).
                    - Recusado: pagamento RECUSADO e pedido continua AGUARDANDO_PAGAMENTO (201). Nova tentativa exige nova chave.
                    - Timeout/falha do gateway: tentativa registrada como ERRO (503). Reenvie com a mesma chave.
                    - Mesma chave de uma tentativa já concluída: devolve o resultado original sem nova cobrança (200, header Idempotent-Replayed: true).""")
    @ApiResponse(responseCode = "201", description = "Tentativa processada (APROVADO ou RECUSADO)",
            content = @Content(schema = @Schema(implementation = PagamentoResponse.class), examples = {
                    @ExampleObject(name = "aprovado", value = """
                            {"id":1,"pedidoId":1,"status":"APROVADO","statusPedido":"PAGO","formaPagamento":"PIX","valor":22.90,
                             "transacaoExternaId":"MOCK-5f0c...","mensagem":"Pagamento aprovado.","idempotencyKey":"9b1d...",
                             "criadoEm":"2026-12-07T12:00:00Z"}"""),
                    @ExampleObject(name = "recusado", value = """
                            {"id":2,"pedidoId":1,"status":"RECUSADO","statusPedido":"AGUARDANDO_PAGAMENTO","formaPagamento":"PIX",
                             "valor":22.90,"transacaoExternaId":"MOCK-77aa...",
                             "mensagem":"Pagamento recusado pela operadora: saldo insuficiente.","idempotencyKey":"c3e4...",
                             "criadoEm":"2026-12-07T12:00:00Z"}""")}))
    @ApiResponse(responseCode = "200", description = "Repetição com a mesma Idempotency-Key (resultado original)")
    @ApiResponse(responseCode = "400", description = "Header Idempotency-Key ausente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "403", description = "COZINHA ou pedido de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Pedido inexistente ou de outro cliente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "409", description = "Pedido não aguarda pagamento ou chave usada em outro pedido",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"PEDIDO_NAO_AGUARDA_PAGAMENTO","message":"O pedido está PAGO e não aceita pagamento.",
                     "details":[],"timestamp":"2026-12-07T12:00:00Z","path":"/pedidos/1/pagamentos","requestId":"b1c2d3"}""")))
    @ApiResponse(responseCode = "503", description = "Gateway não respondeu no tempo limite",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"GATEWAY_INDISPONIVEL","message":"O gateway de pagamento não respondeu em 2000 ms. A tentativa 3 foi registrada como ERRO; reenvie com a mesma Idempotency-Key.",
                     "details":[],"timestamp":"2026-12-07T12:00:00Z","path":"/pedidos/1/pagamentos","requestId":"b1c2d3"}""")))
    public ResponseEntity<?> pagar(@PathVariable Long pedidoId,
                                   @Parameter(description = "Chave única da solicitação", required = true)
                                   @RequestHeader(IDEMPOTENCY_KEY) String idempotencyKey,
                                   @RequestBody(required = false) PagamentoRequest req,
                                   @AuthenticationPrincipal Jwt jwt, HttpServletRequest http) {
        String chave = idempotencyKey.trim();
        if (chave.isEmpty() || chave.length() > 80) {
            throw new ValidacaoException(IDEMPOTENCY_KEY, "Deve ter entre 1 e 80 caracteres.");
        }
        Resultado resultado = pagamentoService.pagar(pedidoId, chave, req == null ? null : req.simulacao(),
                UsuarioAutenticado.de(jwt).solicitante());
        PagamentoResponse corpo = PagamentoResponse.de(resultado.pagamento());

        if (resultado.repeticao()) {
            return ResponseEntity.ok().header(REPLAY, "true").body(corpo);
        }
        if (resultado.pagamento().getStatus() == StatusPagamento.ERRO) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ErroResponse.of("GATEWAY_INDISPONIVEL",
                    corpo.mensagem() + " A tentativa " + corpo.id() + " foi registrada como ERRO; reenvie com a mesma "
                            + IDEMPOTENCY_KEY + ".", null, http.getRequestURI()));
        }
        return ResponseEntity.created(URI.create("/pedidos/" + pedidoId + "/pagamentos")).body(corpo);
    }

    @GetMapping
    @Operation(summary = "Lista as tentativas de pagamento do pedido")
    @ApiResponse(responseCode = "200", description = "Tentativas em ordem cronológica")
    @ApiResponse(responseCode = "404", description = "Pedido inexistente ou de outro cliente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public List<PagamentoResponse> listar(@PathVariable Long pedidoId, @AuthenticationPrincipal Jwt jwt) {
        return pagamentoService.listar(pedidoId, UsuarioAutenticado.de(jwt).solicitante()).stream()
                .map(PagamentoResponse::de).toList();
    }
}
