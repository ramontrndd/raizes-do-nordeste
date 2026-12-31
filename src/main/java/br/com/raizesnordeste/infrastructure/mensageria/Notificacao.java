package br.com.raizesnordeste.infrastructure.mensageria;

/** Comando enviado ao RabbitMQ: uma notificação a entregar por um canal. */
public record Notificacao(String id, Long pedidoId, Long clienteId, String canal, String mensagem) {
}
