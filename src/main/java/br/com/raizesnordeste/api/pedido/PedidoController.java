package br.com.raizesnordeste.api.pedido;

import br.com.raizesnordeste.api.comum.ExemplosErro;
import br.com.raizesnordeste.api.comum.PaginaResponse;
import br.com.raizesnordeste.api.comum.Paginacao;
import br.com.raizesnordeste.api.erro.ErroResponse;
import br.com.raizesnordeste.api.pedido.PedidoDtos.AlterarStatusRequest;
import br.com.raizesnordeste.api.pedido.PedidoDtos.CancelarPedidoRequest;
import br.com.raizesnordeste.api.pedido.PedidoDtos.CriarPedidoRequest;
import br.com.raizesnordeste.api.pedido.PedidoDtos.PedidoResponse;
import br.com.raizesnordeste.api.pedido.PedidoDtos.PedidoResumoResponse;
import br.com.raizesnordeste.application.pedido.PedidoService;
import br.com.raizesnordeste.application.pedido.PedidoService.Filtro;
import br.com.raizesnordeste.domain.model.CanalPedido;
import br.com.raizesnordeste.domain.model.Pedido;
import br.com.raizesnordeste.domain.model.StatusPedido;
import br.com.raizesnordeste.infrastructure.security.UsuarioAutenticado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

@RestController
@RequestMapping("/pedidos")
@RequiredArgsConstructor
@Tag(name = "Pedidos")
public class PedidoController {

    private final PedidoService pedidoService;

    @PostMapping
    @PreAuthorize("hasAnyRole('CLIENTE', 'ATENDENTE', 'GERENTE', 'ADMIN')")
    @Operation(summary = "Cria um pedido em qualquer canal",
            description = "canalPedido é obrigatório (APP, TOTEM, BALCAO, PICKUP, WEB). Preços vêm do cardápio da unidade "
                    + "e o estoque é baixado na mesma transação. O pedido nasce AGUARDANDO_PAGAMENTO. "
                    + "Cliente não usa o canal BALCAO; funcionário só registra pedidos da própria unidade.")
    @ApiResponse(responseCode = "201", description = "Pedido criado")
    @ApiResponse(responseCode = "401", description = "Sem token",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.NAO_AUTENTICADO)))
    @ApiResponse(responseCode = "403", description = "COZINHA ou funcionário de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class),
                    examples = @ExampleObject(value = ExemplosErro.ACESSO_NEGADO)))
    @ApiResponse(responseCode = "404", description = "Unidade ou produto inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "409", description = "Estoque insuficiente, produto indisponível ou unidade fechada",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"ESTOQUE_INSUFICIENTE","message":"Estoque insuficiente para Bolo de Macaxeira. Disponível: 2.",
                     "details":[],"timestamp":"2026-12-07T12:00:00Z","path":"/pedidos","requestId":"b1c2d3"}""")))
    @ApiResponse(responseCode = "422", description = "canalPedido ausente ou inválido, itens vazios, quantidade inválida",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"VALIDACAO","message":"Um ou mais campos são inválidos.",
                     "details":[{"field":"canalPedido","issue":"Valor inválido. Aceitos: [APP, TOTEM, BALCAO, PICKUP, WEB]"}],
                     "timestamp":"2026-12-07T12:00:00Z","path":"/pedidos","requestId":"b1c2d3"}""")))
    public ResponseEntity<PedidoResponse> criar(@Valid @RequestBody CriarPedidoRequest req, @AuthenticationPrincipal Jwt jwt) {
        Pedido pedido = pedidoService.criar(req.dados(), UsuarioAutenticado.de(jwt).solicitante());
        return ResponseEntity.created(URI.create("/pedidos/" + pedido.getId())).body(PedidoResponse.de(pedido));
    }

    @GetMapping
    @Operation(summary = "Lista pedidos (paginado, mais recentes primeiro)",
            description = "Filtros opcionais: canalPedido, status e unidadeId. Cliente vê só os próprios pedidos; "
                    + "funcionário vê os da própria unidade; ADMIN vê todos.")
    @ApiResponse(responseCode = "200", description = "Página de pedidos")
    @ApiResponse(responseCode = "400", description = "Valor de filtro inválido (ex.: canalPedido=FAX)",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "403", description = "Funcionário filtrando outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public PaginaResponse<PedidoResumoResponse> listar(@RequestParam(required = false) CanalPedido canalPedido,
                                                       @RequestParam(required = false) StatusPedido status,
                                                       @RequestParam(required = false) Long unidadeId,
                                                       @RequestParam(defaultValue = "1") int page,
                                                       @RequestParam(defaultValue = "20") int limit,
                                                       @AuthenticationPrincipal Jwt jwt) {
        var pagina = pedidoService.listar(new Filtro(unidadeId, canalPedido, status),
                UsuarioAutenticado.de(jwt).solicitante(),
                Paginacao.de(page, limit, Sort.by(Sort.Direction.DESC, "criadoEm", "id")));
        return PaginaResponse.de(pagina, PedidoResumoResponse::de);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Detalha um pedido com itens e linha do tempo de status")
    @ApiResponse(responseCode = "200", description = "Pedido encontrado")
    @ApiResponse(responseCode = "403", description = "Pedido de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Pedido inexistente ou de outro cliente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public PedidoResponse detalhar(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return PedidoResponse.de(pedidoService.detalhar(id, UsuarioAutenticado.de(jwt).solicitante()));
    }

    @PostMapping("/{id}/cancelar")
    @PreAuthorize("hasAnyRole('CLIENTE', 'ATENDENTE', 'GERENTE', 'ADMIN')")
    @Operation(summary = "Cancela o pedido e devolve os itens ao estoque",
            description = "Cliente cancela apenas antes do pagamento. Atendente e gerente da unidade cancelam até o "
                    + "início do preparo. A ação é registrada na auditoria.")
    @ApiResponse(responseCode = "200", description = "Pedido cancelado")
    @ApiResponse(responseCode = "403", description = "COZINHA ou pedido de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Pedido inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "409", description = "Status não permite cancelamento",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"TRANSICAO_STATUS_INVALIDA","message":"Não é possível alterar o pedido de EM_PREPARO para CANCELADO.",
                     "details":[],"timestamp":"2026-12-07T12:00:00Z","path":"/pedidos/1/cancelar","requestId":"b1c2d3"}""")))
    @ApiResponse(responseCode = "422", description = "Motivo ausente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public PedidoResponse cancelar(@PathVariable Long id, @Valid @RequestBody CancelarPedidoRequest req,
                                   @AuthenticationPrincipal Jwt jwt) {
        return PedidoResponse.de(pedidoService.cancelar(id, req.motivo().trim(), UsuarioAutenticado.de(jwt).solicitante()));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ATENDENTE', 'COZINHA', 'GERENTE', 'ADMIN')")
    @Operation(summary = "Avança o status operacional do pedido",
            description = "COZINHA: PAGO para EM_PREPARO e EM_PREPARO para PRONTO. ATENDENTE: PRONTO para ENTREGUE. "
                    + "GERENTE e ADMIN: todos. Funcionário só altera pedidos da própria unidade. "
                    + "PAGO vem do pagamento e CANCELADO do endpoint de cancelamento.")
    @ApiResponse(responseCode = "200", description = "Status alterado, com o histórico atualizado")
    @ApiResponse(responseCode = "403", description = "Perfil não pode aplicar este status ou pedido de outra unidade",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "404", description = "Pedido inexistente",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    @ApiResponse(responseCode = "409", description = "Transição fora do fluxo",
            content = @Content(schema = @Schema(implementation = ErroResponse.class), examples = @ExampleObject(value = """
                    {"error":"TRANSICAO_STATUS_INVALIDA","message":"Não é possível alterar o pedido de AGUARDANDO_PAGAMENTO para EM_PREPARO.",
                     "details":[],"timestamp":"2026-12-07T12:00:00Z","path":"/pedidos/1/status","requestId":"b1c2d3"}""")))
    @ApiResponse(responseCode = "422", description = "Status ausente, inválido, PAGO ou CANCELADO",
            content = @Content(schema = @Schema(implementation = ErroResponse.class)))
    public PedidoResponse alterarStatus(@PathVariable Long id, @Valid @RequestBody AlterarStatusRequest req,
                                        @AuthenticationPrincipal Jwt jwt) {
        return PedidoResponse.de(pedidoService.alterarStatus(id, req.status(), UsuarioAutenticado.de(jwt).solicitante()));
    }
}
