# Descrição dos casos de uso críticos (Fluxo A)

Os casos abaixo formam o fluxo crítico do MVP: **Realizar pedido → Solicitar pagamento → Atualizar status**. A visão geral dos atores e de todos os casos de uso está em [`diagramas/casos-de-uso.png`](diagramas/casos-de-uso.png). A interação entre as camadas está em [`diagramas/sequencia-fluxo-a.png`](diagramas/sequencia-fluxo-a.png).

Em caso de erro, todas as respostas seguem o padrão `{error, message, details[], timestamp, path, requestId}`, descrito no README.

---

## UC04 — Realizar pedido

| Item | Descrição |
|---|---|
| **Objetivo** | Registrar um pedido em uma unidade, por qualquer canal, reservando os itens no estoque local. |
| **Atores** | Cliente (APP, WEB, TOTEM, PICKUP) e Atendente/Gerente (BALCAO ou em nome de um cliente). Admin pode atuar em qualquer unidade. |
| **Endpoint** | `POST /pedidos` (JWT obrigatório) |
| **Inclui** | UC05 Validar itens e baixar estoque; UC19 Registrar auditoria |
| **Estendido por** | UC06 Resgatar pontos (quando `pontosResgatar` é informado) |

### Pré-condições
1. O ator está autenticado com um token válido de usuário ativo e não anonimizado.
2. A unidade existe e está ativa.
3. Os produtos estão no cardápio da unidade, com preço definido, e há saldo no estoque da unidade.

### Fluxo principal
1. O ator envia `unidadeId`, `canalPedido`, `formaPagamento` e a lista de `itens` (`produtoId`, `quantidade`).
2. O sistema valida o formato do corpo da requisição.
3. O sistema identifica o cliente do pedido:
   - quando o ator é Cliente, o cliente é ele mesmo;
   - quando o ator é funcionário, é o `clienteId` informado, ou nenhum no caso de venda de balcão anônima.
4. O sistema verifica se a unidade está ativa e aberta no horário atual (fuso America/Sao_Paulo).
5. Para cada item, o sistema confere se o produto:
   - está ativo no cardápio da unidade;
   - está dentro da janela de disponibilidade (produtos sazonais);
   - é compatível com o tipo de cozinha da unidade.
6. O sistema grava o preço do cardápio no item (o histórico de preço fica congelado) e calcula o subtotal e o total. Quando o mesmo produto aparece repetido, as quantidades são somadas em um único item.
7. O sistema salva o pedido com status `AGUARDANDO_PAGAMENTO` e registra a primeira entrada no histórico de status.
8. O sistema bloqueia as linhas de estoque dos produtos (lock pessimista, sempre na ordem do id do produto) e faz a baixa, registrando uma movimentação `VENDA` para cada item.
9. O sistema registra a auditoria `PEDIDO_CRIADO` na mesma transação.
10. O sistema responde **201 Created**, com o header `Location` e o pedido completo (itens, total, status e histórico).

### Fluxo alternativo
- **A1. Resgate de pontos (UC06).** Quando `pontosResgatar` é informado, o sistema calcula o desconto antes do passo 7:
  - os pontos devem ser múltiplos de 100, e cada 100 pontos valem R$ 5,00;
  - o desconto não pode passar de 50% do subtotal;
  - o cliente precisa ter consentimento de fidelidade ativo e saldo suficiente.

  Os pontos são debitados com um movimento `RESGATE`, ligado ao pedido.

### Exceções
| Código | HTTP | Situação |
|---|---|---|
| `NAO_AUTENTICADO` / `TOKEN_INVALIDO` | 401 | Sem token, token expirado ou usuário inativo/anonimizado |
| `ACESSO_NEGADO` | 403 | Funcionário registrando pedido em unidade que não é a sua |
| `VALIDACAO` | 422 | Campo obrigatório ausente, lista de itens vazia, quantidade fora de 1..50, enum inválido, Cliente usando canal BALCAO ou resgate fora das regras |
| `RECURSO_NAO_ENCONTRADO` | 404 | Unidade, produto ou cliente informado inexistente |
| `UNIDADE_INATIVA` / `UNIDADE_FECHADA` | 409 | Unidade desativada ou fora do horário de funcionamento |
| `PRODUTO_INDISPONIVEL_NA_UNIDADE` | 409 | Produto fora do cardápio, inativo, fora da época ou incompatível com a cozinha |
| `ESTOQUE_INSUFICIENTE` | 409 | Saldo menor que a quantidade pedida. A mensagem informa o disponível |
| `PONTOS_INSUFICIENTES` / `CONSENTIMENTO_FIDELIDADE_AUSENTE` | 409 | Resgate sem saldo ou sem consentimento |

Em qualquer exceção a transação é desfeita por inteiro: nenhum pedido, baixa de estoque, débito de pontos ou auditoria fica gravado.

### Pós-condições
- **Sucesso:**
  - o pedido existe com status `AGUARDANDO_PAGAMENTO`;
  - o estoque da unidade foi reduzido, com uma movimentação por item;
  - os pontos resgatados (se houver) foram debitados;
  - há um registro `PEDIDO_CRIADO` na auditoria.
- **Falha:** o estado do sistema fica inalterado.

### Regras de negócio
- **RN01.** O pedido pertence a uma única unidade, e preço e disponibilidade são sempre os do cardápio dessa unidade.
- **RN02.** `canalPedido` é obrigatório (APP, TOTEM, BALCAO, PICKUP, WEB). BALCAO é exclusivo de funcionários.
- **RN03.** O estoque é baixado na criação do pedido e devolvido no cancelamento. Isso evita vender o mesmo item duas vezes no horário de pico.
- **RN04.** Pedidos simultâneos dos mesmos itens são serializados pelo lock da linha de estoque. A ordem fixa de bloqueio evita deadlock.
- **RN05.** Unidades de cozinha reduzida não oferecem produtos que exigem cozinha completa.
- **RN06.** O desconto de fidelidade é limitado a 50% do subtotal.

---

## UC07 — Solicitar pagamento

| Item | Descrição |
|---|---|
| **Objetivo** | Solicitar ao gateway externo a autorização do pagamento de um pedido e refletir o resultado no status do pedido. |
| **Atores** | Cliente (dono do pedido), Atendente/Gerente da unidade e Admin. O ator secundário é o Gateway de Pagamento (sistema externo, simulado por `GatewayPagamentoMock`). |
| **Endpoint** | `POST /pedidos/{pedidoId}/pagamentos`, com o header `Idempotency-Key` obrigatório |
| **Inclui** | UC19 Registrar auditoria |

### Pré-condições
1. O ator está autenticado e tem acesso ao pedido:
   - o Cliente só acessa os próprios pedidos;
   - o funcionário só acessa pedidos da sua unidade.
2. O pedido está em `AGUARDANDO_PAGAMENTO`.
3. O canal gerou uma `Idempotency-Key` única para a tentativa (por exemplo, um UUID).

### Fluxo principal
1. O ator envia a requisição com `Idempotency-Key`. No ambiente de demonstração, o campo opcional `simulacao` (APROVAR, RECUSAR ou TIMEOUT) escolhe a resposta do mock.
2. O sistema bloqueia a linha do pedido (lock pessimista), o que impede dois pagamentos simultâneos do mesmo pedido.
3. O sistema procura um pagamento com a mesma chave. Não existe nenhum, então segue em frente.
4. O sistema confirma que o pedido está em `AGUARDANDO_PAGAMENTO`.
5. O sistema cria o pagamento `PENDENTE` com o valor e a forma de pagamento do pedido.
6. O sistema chama o gateway com tempo limite (`PAGAMENTO_TIMEOUT_MS`, padrão 2000 ms).
7. O gateway aprova:
   - o pagamento passa a `APROVADO`, com o id da transação externa e o payload de resposta;
   - o pedido passa a `PAGO`, e o histórico registra a mudança como feita pelo sistema;
   - se o cliente tem consentimento de fidelidade, recebe 1 ponto por real pago.
8. O sistema registra a auditoria `PAGAMENTO_APROVADO`.
9. O sistema responde **201 Created**, com o pagamento e o novo status do pedido.

### Fluxos alternativos
- **A1. Pagamento recusado.** No passo 7, o gateway nega:
  - o pagamento fica `RECUSADO`, com a mensagem do gateway;
  - o pedido continua em `AGUARDANDO_PAGAMENTO`;
  - a auditoria registra `PAGAMENTO_RECUSADO`, e a resposta é **201**, com `status: RECUSADO` e a mensagem.

  Uma nova tentativa exige uma nova chave.
- **A2. Repetição da mesma chave (idempotência).** No passo 3, o sistema encontra um pagamento com a chave, no mesmo pedido, já em estado definitivo (APROVADO, RECUSADO ou ESTORNADO). Ele devolve esse resultado sem chamar o gateway: **200 OK**, com o header `Idempotent-Replayed: true`. Não há cobrança duplicada.
- **A3. Timeout ou falha do gateway.** No passo 6, o gateway não responde a tempo ou a chamada falha:
  - o pagamento fica `ERRO`, e o pedido continua em `AGUARDANDO_PAGAMENTO`;
  - a auditoria registra `PAGAMENTO_ERRO`, e a resposta é **503** `GATEWAY_INDISPONIVEL`.

  O canal reenvia **com a mesma chave**: a tentativa em `ERRO` é reaproveitada e o gateway é chamado de novo.

### Exceções
| Código | HTTP | Situação |
|---|---|---|
| `PARAMETRO_AUSENTE` | 400 | Header `Idempotency-Key` ausente |
| `NAO_AUTENTICADO` / `TOKEN_INVALIDO` | 401 | Sem token ou token inválido |
| `ACESSO_NEGADO` | 403 | Funcionário de outra unidade ou perfil sem permissão (Cozinha) |
| `RECURSO_NAO_ENCONTRADO` | 404 | Pedido inexistente ou de outro cliente. O cliente não descobre se o pedido de terceiros existe |
| `PEDIDO_NAO_AGUARDA_PAGAMENTO` | 409 | Pedido já pago, cancelado ou em outra etapa |
| `IDEMPOTENCY_KEY_REUTILIZADA` | 409 | Chave já usada em outro pedido |
| `GATEWAY_INDISPONIVEL` | 503 | Timeout ou falha do gateway (A3) |

### Pós-condições
- **Aprovado:**
  - o pagamento está `APROVADO`, e o pedido está `PAGO`, pronto para a cozinha;
  - os pontos foram creditados (quando há consentimento);
  - a auditoria foi gravada.
- **Recusado ou erro:** a tentativa fica registrada e o pedido continua aguardando pagamento.
- **Em todos os casos:** cada tentativa fica guardada em `pagamento` e pode ser consultada em `GET /pedidos/{id}/pagamentos`.

### Regras de negócio
- **RN07.** O pagamento é desacoplado do pedido: cada tentativa é um registro próprio, e o pedido só muda para `PAGO` com aprovação.
- **RN08.** A `Idempotency-Key` é única no sistema. Repetir uma chave já concluída nunca gera nova cobrança.
- **RN09.** Uma falha técnica (ERRO) é diferente de uma recusa de negócio (RECUSADO): só a falha técnica pode ser refeita com a mesma chave.
- **RN10.** A chamada ao gateway tem tempo limite, para que uma lentidão externa não prenda conexões da API no horário de pico.
- **RN11.** O gateway é acessado pela interface `GatewayPagamento`. Trocar o mock por um provedor real não altera o domínio nem os casos de uso.
- **RN12.** Quando um pedido `PAGO` é cancelado, o pagamento é estornado (`ESTORNADO`), e o estoque e os pontos são devolvidos.

---

## UC08 — Atualizar status do pedido (resumo)

| Item | Descrição |
|---|---|
| **Atores** | Cozinha (EM_PREPARO, PRONTO), Atendente (ENTREGUE), Gerente e Admin (todos) |
| **Endpoint** | `PATCH /pedidos/{id}/status` |
| **Transições válidas** | `PAGO → EM_PREPARO → PRONTO → ENTREGUE`. `PAGO` só é definido pelo pagamento, e `CANCELADO` só pelo endpoint de cancelamento |
| **Exceções** | 403 (perfil não pode aplicar aquele status ou unidade diferente), 409 `TRANSICAO_STATUS_INVALIDA`, 422 (status `PAGO`/`CANCELADO` via PATCH) |
| **Pós-condição** | Nova entrada em `pedido_status_historico` (status, usuário, data) e auditoria `PEDIDO_STATUS_ALTERADO` |

A máquina de estados completa está em [`diagramas/estados-pedido.png`](diagramas/estados-pedido.png).
