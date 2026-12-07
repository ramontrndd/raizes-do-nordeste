package br.com.raizesnordeste.application.pagamento;

import br.com.raizesnordeste.domain.model.FormaPagamento;

import java.math.BigDecimal;

/**
 * Porta para o provedor de pagamento externo. O domínio só solicita e recebe aprovação ou recusa;
 * trocar o mock por um provedor real exige apenas outra implementação desta interface.
 */
public interface GatewayPagamento {

    RespostaGateway autorizar(Solicitacao solicitacao);

    RespostaGateway estornar(String transacaoExternaId, BigDecimal valor);

    /** Simulação só tem efeito no gateway mock. */
    enum Simulacao { APROVAR, RECUSAR, TIMEOUT }

    record Solicitacao(Long pedidoId, BigDecimal valor, FormaPagamento forma, String idempotencyKey,
                       Simulacao simulacao) {
    }

    record RespostaGateway(boolean aprovado, String transacaoId, String mensagem, String payload) {
    }
}
