package br.com.raizesnordeste.infrastructure.persistence;

import br.com.raizesnordeste.TestcontainersConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Valida o schema criado pelas migrations e as restrições aplicadas pelo banco. */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
@Testcontainers(disabledWithoutDocker = true)
@Transactional
class SchemaBancoDadosTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @DisplayName("Cria as 13 tabelas do modelo de dados e as 2 da mensageria")
    void criaTodasAsTabelasDoDer() {
        List<String> tabelas = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_name NOT LIKE 'databasechangelog%'
                """, String.class);

        assertThat(tabelas).containsExactlyInAnyOrder(
                "unidade", "produto", "cardapio_unidade", "estoque", "movimentacao_estoque",
                "usuario", "consentimento", "fidelidade_movimento",
                "pedido", "item_pedido", "pedido_status_historico", "pagamento",
                "auditoria_log",
                // Mensageria: outbox de eventos e idempotência do worker de notificações
                "outbox_evento", "notificacao_enviada");
    }

    @Test
    @DisplayName("Seed carrega unidades, produtos, usuários por perfil, cardápios e estoques")
    void carregaDadosIniciais() {
        assertThat(contar("unidade")).isEqualTo(3);
        assertThat(contar("produto")).isEqualTo(10);
        assertThat(jdbc.queryForList("SELECT DISTINCT perfil FROM usuario", String.class))
                .containsExactlyInAnyOrder("ADMIN", "GERENTE", "ATENDENTE", "COZINHA", "CLIENTE");
        assertThat(contar("estoque")).isEqualTo(contar("cardapio_unidade"));
    }

    @Test
    @DisplayName("Unidade de cozinha reduzida não oferece produto que exige cozinha completa")
    void cozinhaReduzidaSemProdutoDeCozinhaCompleta() {
        Integer incompativeis = jdbc.queryForObject("""
                SELECT count(*) FROM cardapio_unidade c
                JOIN unidade u ON u.id = c.unidade_id
                JOIN produto p ON p.id = c.produto_id
                WHERE u.tipo_cozinha = 'REDUZIDA' AND p.exige_cozinha_completa
                """, Integer.class);
        assertThat(incompativeis).isZero();
    }

    @Test
    @DisplayName("Banco impede saldo de estoque negativo")
    void impedeEstoqueNegativo() {
        assertThatThrownBy(() -> jdbc.update("UPDATE estoque SET quantidade = -1 WHERE id = (SELECT min(id) FROM estoque)"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_estoque_quantidade");
    }

    @Test
    @DisplayName("Banco rejeita canal de pedido fora do enum")
    void rejeitaCanalInvalido() {
        assertThatThrownBy(() -> inserirPedido("DRIVE_THRU", 10.00))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("ck_pedido_canal");
    }

    @Test
    @DisplayName("Permite no máximo um pagamento APROVADO por pedido")
    void umPagamentoAprovadoPorPedido() {
        long pedidoId = inserirPedido("TOTEM", 22.90);
        inserirPagamento(pedidoId, "chave-1", "RECUSADO");
        inserirPagamento(pedidoId, "chave-2", "APROVADO");

        assertThatThrownBy(() -> inserirPagamento(pedidoId, "chave-3", "APROVADO"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_pagamento_aprovado_por_pedido");
    }

    @Test
    @DisplayName("Idempotency-Key não pode se repetir")
    void idempotencyKeyUnica() {
        long pedidoId = inserirPedido("APP", 22.90);
        inserirPagamento(pedidoId, "mesma-chave", "RECUSADO");

        assertThatThrownBy(() -> inserirPagamento(pedidoId, "mesma-chave", "APROVADO"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_pagamento_idempotency_key");
    }

    @Test
    @DisplayName("Auditoria é somente inserção: DELETE bloqueado")
    void auditoriaBloqueiaDelete() {
        jdbc.update("INSERT INTO auditoria_log (acao, entidade, entidade_id) VALUES ('TESTE', 'pedido', '1')");

        assertThatThrownBy(() -> jdbc.update("DELETE FROM auditoria_log"))
                .isInstanceOf(UncategorizedSQLException.class)
                .hasMessageContaining("append-only");
    }

    @Test
    @DisplayName("Auditoria é somente inserção: UPDATE bloqueado")
    void auditoriaBloqueiaUpdate() {
        jdbc.update("INSERT INTO auditoria_log (acao, entidade, entidade_id) VALUES ('TESTE', 'pedido', '1')");

        assertThatThrownBy(() -> jdbc.update("UPDATE auditoria_log SET acao = 'ALTERADA'"))
                .isInstanceOf(UncategorizedSQLException.class)
                .hasMessageContaining("append-only");
    }

    private int contar(String tabela) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabela, Integer.class);
    }

    private long inserirPedido(String canal, double total) {
        return jdbc.queryForObject("""
                INSERT INTO pedido (unidade_id, criado_por_id, canal_pedido, status, forma_pagamento, subtotal, desconto, total)
                VALUES ((SELECT min(id) FROM unidade), (SELECT min(id) FROM usuario), ?, 'AGUARDANDO_PAGAMENTO', 'MOCK', ?, 0, ?)
                RETURNING id
                """, Long.class, canal, total, total);
    }

    private void inserirPagamento(long pedidoId, String chave, String status) {
        jdbc.update("""
                INSERT INTO pagamento (pedido_id, idempotency_key, status, forma_pagamento, valor)
                VALUES (?, ?, ?, 'MOCK', 22.90)
                """, pedidoId, chave, status);
    }
}
