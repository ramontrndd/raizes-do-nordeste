package br.com.raizesnordeste.infrastructure.pagamento;

import br.com.raizesnordeste.application.pagamento.GatewayPagamento;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Gateway simulado e determinístico: aprova por padrão, recusa com simulacao=RECUSAR e
 * demora além do timeout com simulacao=TIMEOUT. Nenhum dado de cartão é recebido ou armazenado.
 */
@Slf4j
@Component
public class GatewayPagamentoMock implements GatewayPagamento {

    private final ObjectMapper objectMapper;
    private final long atrasoTimeoutMs;

    public GatewayPagamentoMock(ObjectMapper objectMapper,
                                @Value("${app.pagamento.mock.atraso-timeout-ms:3000}") long atrasoTimeoutMs) {
        this.objectMapper = objectMapper;
        this.atrasoTimeoutMs = atrasoTimeoutMs;
    }

    @Override
    public RespostaGateway autorizar(Solicitacao s) {
        Simulacao simulacao = s.simulacao() == null ? Simulacao.APROVAR : s.simulacao();
        log.info("Gateway mock: autorização do pedido {} ({})", s.pedidoId(), simulacao);
        if (simulacao == Simulacao.TIMEOUT) {
            dormir(atrasoTimeoutMs);
        }
        boolean aprovado = simulacao == Simulacao.APROVAR;
        String transacao = "MOCK-" + UUID.randomUUID();
        String codigo = aprovado ? "00" : "51";
        String mensagem = aprovado ? "Pagamento aprovado." : "Pagamento recusado pela operadora: saldo insuficiente.";
        return new RespostaGateway(aprovado, transacao, mensagem, payload(transacao, codigo, mensagem, s.valor()));
    }

    @Override
    public RespostaGateway estornar(String transacaoExternaId, BigDecimal valor) {
        log.info("Gateway mock: estorno da transação {}", transacaoExternaId);
        String mensagem = "Estorno realizado.";
        return new RespostaGateway(true, transacaoExternaId, mensagem, payload(transacaoExternaId, "00", mensagem, valor));
    }

    private String payload(String transacao, String codigo, String mensagem, BigDecimal valor) {
        Map<String, Object> corpo = new LinkedHashMap<>();
        corpo.put("provedor", "MOCK");
        corpo.put("transacaoId", transacao);
        corpo.put("codigoRetorno", codigo);
        corpo.put("mensagem", mensagem);
        corpo.put("valor", valor);
        return objectMapper.writeValueAsString(corpo);
    }

    private void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
