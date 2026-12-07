package br.com.raizesnordeste.domain.model;

import java.util.EnumSet;
import java.util.Set;

/** Ciclo de vida do pedido. Cada status conhece os próximos permitidos. */
public enum StatusPedido {
    AGUARDANDO_PAGAMENTO, PAGO, EM_PREPARO, PRONTO, ENTREGUE, CANCELADO;

    public Set<StatusPedido> proximos() {
        return switch (this) {
            case AGUARDANDO_PAGAMENTO -> EnumSet.of(PAGO, CANCELADO);
            case PAGO -> EnumSet.of(EM_PREPARO, CANCELADO);
            case EM_PREPARO -> EnumSet.of(PRONTO);
            case PRONTO -> EnumSet.of(ENTREGUE);
            case ENTREGUE, CANCELADO -> EnumSet.noneOf(StatusPedido.class);
        };
    }

    public boolean podeIrPara(StatusPedido novo) {
        return proximos().contains(novo);
    }
}
