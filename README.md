# Raízes do Nordeste — API Back-End

API REST multicanal (App, Totem, Balcão, Pick-up e Web) para a rede de lanchonetes **Raízes do Nordeste**. Ela cobre cardápio e estoque por unidade, pedidos, integração com um gateway de pagamento (simulado), programa de fidelidade com consentimento (LGPD), auditoria de operações sensíveis e mensageria com Kafka e RabbitMQ.

> Projeto Multidisciplinar — Trilha Back-End.

## Links

| Recurso | Endereço |
|---|---|
| Repositório | https://github.com/ramontrndd/raizes-do-nordeste |
| Swagger UI (local) | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON (local) | http://localhost:8080/v3/api-docs |
| Health check (local) | http://localhost:8080/actuator/health |
| Painel da cozinha (local) | http://localhost:8080/painel.html |
| Kafka UI (local) | http://localhost:8085 |
| Administração do RabbitMQ (local) | http://localhost:15672 (`raizes` / `raizes`) |
| Coleção Postman | [`postman/raizes-do-nordeste.postman_collection.json`](postman/raizes-do-nordeste.postman_collection.json) + [environment](postman/raizes-do-nordeste.postman_environment.json) |
| Diagramas (UML e DER) | [`docs/diagramas/`](docs/diagramas/) |
| Casos de uso detalhados | [`docs/casos-de-uso.md`](docs/casos-de-uso.md) |

## Status do projeto

- [x] Estrutura do projeto (Spring Boot 4, camadas, Docker Compose, Liquibase)
- [x] Segurança base (JWT stateless, BCrypt) e documentação OpenAPI
- [x] Modelo de dados (DER)
- [x] Diagramas UML (casos de uso, classes, sequência, estados e arquitetura)
- [x] Migrations do banco e dados iniciais (seed)
- [x] Padrão de erro da API
- [x] Autenticação e cadastro de usuários
- [x] Unidades, produtos e cardápio por unidade
- [x] Estoque por unidade
- [x] Pedidos (multicanal)
- [x] Pagamento (mock) e atualização de status
- [x] Fidelidade e consentimento (LGPD)
- [x] Auditoria
- [x] Coleção Postman e plano de testes
- [x] Mensageria: eventos do pedido no Kafka e notificações no RabbitMQ

## Tecnologias

| Camada | Tecnologia |
|---|---|
| Linguagem | Java 21 |
| Framework | Spring Boot 4.2 (Web MVC, Data JPA, Validation, Security, Actuator) |
| Banco de dados | PostgreSQL 17 |
| Versionamento do banco | Liquibase |
| Mensageria | Apache Kafka 4.1 (eventos do pedido) e RabbitMQ 4.1 (notificações) |
| Autenticação | JWT (OAuth2 Resource Server, HS256) + BCrypt |
| Documentação | springdoc-openapi (Swagger UI) |
| Testes | JUnit 5, Spring Boot Test, Testcontainers |
| Build | Maven (via Maven Wrapper) |
| Infraestrutura local | Docker e Docker Compose |

## Pré-requisitos

- **JDK 21**: `java -version` deve mostrar 21.x
- **Docker** e **Docker Compose**: `docker compose version`
- Maven **não** é necessário (o projeto usa `./mvnw`)

## Como executar

### 1. Clonar o repositório
```bash
git clone https://github.com/ramontrndd/raizes-do-nordeste.git
cd raizes-do-nordeste
```

### 2. Configurar as variáveis de ambiente
```bash
cp .env.example .env
```

| Variável | Padrão | Descrição |
|---|---|---|
| `DB_HOST` | `localhost` | Host do PostgreSQL |
| `DB_PORT` | `5432` | Porta do PostgreSQL |
| `DB_NAME` | `raizes_nordeste` | Nome do banco |
| `DB_USERNAME` / `DB_PASSWORD` | `raizes` / `raizes` | Credenciais do banco |
| `SERVER_PORT` | `8080` | Porta da API |
| `JWT_SECRET` | *(valor de desenvolvimento)* | Segredo HMAC do JWT, **mínimo 32 caracteres** |
| `JWT_EXPIRATION_SECONDS` | `3600` | Validade do token |
| `PAGAMENTO_TIMEOUT_MS` | `2000` | Tempo máximo de espera pelo gateway de pagamento |
| `VALIDAR_HORARIO_FUNCIONAMENTO` | `true` | Recusa pedidos fora do horário da unidade. Use `false` para demonstrar a API a qualquer hora |
| `MENSAGERIA_HABILITADA` | `true` | Liga Kafka, RabbitMQ e a publicação da outbox. Com `false`, a API funciona só com o PostgreSQL |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Endereço do Kafka |
| `RABBITMQ_HOST` | `localhost` | Host do RabbitMQ |
| `RABBITMQ_USERNAME` / `RABBITMQ_PASSWORD` | `raizes` / `raizes` | Credenciais do RabbitMQ |
| `NOTIFICACOES_TAXA_FALHA` | `0.3` | Probabilidade (0 a 1) de falha simulada no envio de notificações, para demonstrar retry e DLQ |
| `LIQUIBASE_CONTEXTS` | `seed` | `seed` carrega os dados iniciais de demonstração |

### 3. Subir o banco de dados e os brokers
```bash
docker compose up -d
```
Sobe o PostgreSQL, o Kafka, o Kafka UI e o RabbitMQ.

Para usar a API sem mensageria, suba só o banco com `docker compose up -d postgres` e defina no `.env`:
```properties
MENSAGERIA_HABILITADA=false
MANAGEMENT_HEALTH_RABBIT_ENABLED=false
```
A segunda variável evita que o health check acuse a falta do RabbitMQ.

### 4. Iniciar a API
```bash
./mvnw spring-boot:run
```
As migrations do Liquibase rodam automaticamente na inicialização: criam as 15 tabelas e carregam os dados de demonstração (seed). Não é preciso criar tabelas manualmente.

### 5. Acessar a documentação
Abra http://localhost:8080/swagger-ui.html. Para chamar rotas protegidas, use o botão **Authorize** e informe o token JWT.

### Alternativa: tudo em containers
```bash
docker compose --profile app up -d --build
```

## Testes

```bash
./mvnw verify
```
Os testes de integração sobem um PostgreSQL real com **Testcontainers**, e o de mensageria sobe também Kafka e RabbitMQ (é preciso ter o Docker rodando). Sem Docker, esses testes são ignorados automaticamente.

| Classe | O que valida |
|---|---|
| `RaizesDoNordesteApplicationTests` | A aplicação sobe com o banco real |
| `AuthControllerTest` | Login válido, senha errada e e-mail inexistente (401 com a mesma mensagem), campo ausente (422), JSON malformado (400) e formato padrão de erro |
| `UsuarioControllerTest` | Cadastro com consentimento (201, senha só como hash BCrypt), e-mail duplicado (409), formato inválido (422), minimização LGPD, acesso sem token e com token inválido (401), `/usuarios/me` sem expor a senha e rota inexistente (404) |
| `UnidadeProdutoControllerTest` | Listagens públicas paginadas, `limit` acima de 100 (422), filtro por categoria, produto inexistente (404), cadastro por ADMIN (201), nome duplicado (409), GERENTE sem permissão (403), sem token (401), período sazonal e horário inválidos (422), região inexistente (422) e desativação de unidade |
| `CardapioControllerTest` | Cardápio com e sem produto sazonal conforme a data, item esgotado como indisponível, unidade inexistente (404), GERENTE incluindo item na própria unidade (201, estoque criado zerado), GERENTE de outra unidade e ATENDENTE (403), produto de cozinha completa em unidade reduzida (409), item repetido (409), preço zero (422), alteração de preço e retirada do item |
| `EstoqueTest` | Unitário de domínio: entrada, saída, saldo insuficiente sem alterar o saldo, ajuste de inventário, validações, baixa por venda e estorno |
| `EstoqueControllerTest` | Saldo da unidade para gerente e cozinha (200), cliente e funcionário de outra unidade (403), sem token (401), entrada com movimentação e auditoria (201, com `requestId`), saída sem saldo (409 sem auditoria), ajuste, tipo `VENDA` manual (422), campos inválidos (422), produto fora da unidade (404), atendente (403) e histórico filtrado |
| `PedidoTest` | Unitário de domínio: pedido nasce aguardando pagamento, total calculado pelos itens, produto repetido somado, fluxo completo de status, transições inválidas, cancelamento e horário de funcionamento |
| `PedidoControllerTest` | Criação pelo APP (201, total no servidor, baixa de estoque, auditoria), `canalPedido` ausente ou inválido (422), itens inválidos (422), estoque insuficiente (409), produto fora da época (409) e inexistente (404), cliente no BALCAO (422), atendente no balcão (201), atendente de outra unidade e cozinha (403), sem token (401), filtro por canal e escopo por perfil, pedido de outro cliente (404), cancelamento com estorno e auditoria, cancelamento repetido (409) e sem motivo (422) |
| `PagamentoTest` | Unitário de domínio: tentativa nasce pendente com o valor do pedido, ERRO permite nova tentativa, resultado definitivo não muda e só aprovado é estornado |
| `FluxoPedidoPagamentoTest` | Fluxo A completo: pagamento aprovado (pedido PAGO, auditoria), idempotência (200 com `Idempotent-Replayed`), pedido já pago (409), recusado e nova tentativa, timeout do gateway (503 e repetição com a mesma chave), chave ausente (400) ou de outro pedido (409), pedido de outro cliente (404), status pela cozinha e entrega pelo atendente, transições e perfis inválidos (409/422/403), cancelamento de pedido pago com estorno e pedido em preparo (409) |
| `ProgramaFidelidadeTest` | Unitário de domínio: 1 ponto por real, 100 pontos = R$ 5,00, múltiplos de 100 e limite de 50% |
| `FidelidadeLgpdTest` | Crédito de pontos com consentimento e ausência sem ele, resgate com desconto e estorno no cancelamento, resgates inválidos (409/422), revogação do consentimento (apaga data de nascimento e para o acúmulo), exclusão da própria conta (anonimização, token invalidado, pedidos preservados), consulta de dados pessoais auditada e anonimização pelo ADMIN |
| `AuditoriaControllerTest` | Consulta pelo ADMIN com filtros por ação, entidade e período, detalhes em JSON e `requestId`, ordem mais recente primeiro, período invertido (422), gerente (403) e sem token (401) |
| `MensageriaIntegracaoTest` | Com Kafka e RabbitMQ reais: pedido pago sai da outbox, atualiza o painel e gera um único push; mudança de status chega ao painel; notificação entregue duas vezes é descartada; o painel público não expõe cliente nem valor |
| `SchemaBancoDadosTest` | As migrations criam as 15 tabelas do DER, o seed é carregado e o banco aplica as regras: estoque nunca negativo, canal de pedido válido, no máximo um pagamento aprovado por pedido, `Idempotency-Key` única e auditoria somente inserção |

## Coleção Postman

A pasta `postman/` contém a coleção e o environment local.

1. No Postman, importe os dois arquivos (**Import** > selecione `raizes-do-nordeste.postman_collection.json` e `raizes-do-nordeste.postman_environment.json`).
2. Selecione o environment **Raízes do Nordeste - Local** (`baseUrl` = `http://localhost:8080`).
3. Com a API rodando e o seed carregado, abra o **Collection Runner** e execute a coleção inteira, **na ordem das pastas**:
   `01 - Auth` → `02 - Catálogo` → `03 - Pedidos` → `04 - Pagamento` → `05 - Status do pedido` → `06 - Fidelidade e LGPD` → `07 - Auditoria` → `08 - Painel da cozinha`.

Os logins da pasta `01 - Auth` salvam os tokens de cada perfil no environment, e as requisições seguintes reaproveitam os IDs criados (pedido pago, pedido recusado). Cada requisição tem asserções de status e de conteúdo, e um teste da coleção confere que **todo erro** segue o formato padrão e traz o header `X-Request-Id`. A coleção pode ser executada várias vezes sobre o mesmo banco.

> As unidades aceitam pedidos das 06h às 22h. Para rodar a coleção fora desse horário, suba a API com `VALIDAR_HORARIO_FUNCIONAMENTO=false`.

Pela linha de comando, com [Newman](https://github.com/postmanlabs/newman) via Docker:

```bash
docker run --rm --network host -v "$PWD/postman":/etc/newman postman/newman:6-alpine \
  run raizes-do-nordeste.postman_collection.json -e raizes-do-nordeste.postman_environment.json
```

### Plano de testes (cenários da coleção)

| ID | Cenário | Requisição | Pré-condição | Resultado esperado |
|---|---|---|---|---|
| CT01 | Login válido | `POST /auth/login` | Seed carregado | 200 com `accessToken` |
| CT02 | Senha incorreta | `POST /auth/login` | — | 401 `CREDENCIAIS_INVALIDAS` |
| CT03 | Paginação fora do limite | `GET /produtos?limit=101` | — | 422 `VALIDACAO` em `limit` |
| CT04 | Gerente de outra unidade | `POST /unidades/1/cardapio` | Token do gerente de SP | 403 `ACESSO_NEGADO` |
| CT05 | Criar pedido pelo APP | `POST /pedidos` | Token do cliente | 201, `AGUARDANDO_PAGAMENTO`, total 51,70 |
| CT06 | Pedido sem token | `POST /pedidos` | — | 401 `NAO_AUTENTICADO` |
| CT07 | `canalPedido` ausente | `POST /pedidos` | Token do cliente | 422 em `canalPedido` |
| CT08 | `canalPedido` inválido | `POST /pedidos` | Token do cliente | 422 listando os canais aceitos |
| CT09 | Quantidade zero | `POST /pedidos` | Token do cliente | 422 em `itens[0].quantidade` |
| CT10 | Produto inexistente | `POST /pedidos` | Token do cliente | 404 `RECURSO_NAO_ENCONTRADO` |
| CT11 | Estoque insuficiente | `POST /pedidos` | Bolo de Macaxeira com saldo 2 | 409 `ESTOQUE_INSUFICIENTE` |
| CT12 | Perfil sem permissão | `POST /pedidos` | Token da cozinha | 403 `ACESSO_NEGADO` |
| CT13 | Filtro por canal | `GET /pedidos?canalPedido=APP` | Pedido criado no CT05 | 200, apenas pedidos do APP |
| CT14 | Pagamento aprovado | `POST /pedidos/{id}/pagamentos` | Pedido do CT05 | 201 `APROVADO`, pedido `PAGO` |
| CT15 | Idempotência | `POST /pedidos/{id}/pagamentos` | Mesma chave do CT14 | 200 com `Idempotent-Replayed: true` |
| CT16 | Pagamento recusado | `POST /pedidos/{id}/pagamentos` | Segundo pedido | 201 `RECUSADO`, pedido segue `AGUARDANDO_PAGAMENTO` |
| CT17 | Avanço de status | `PATCH /pedidos/{id}/status` | Pedido pago, token da cozinha | 200 `EM_PREPARO` |
| CT18 | Transição inválida | `PATCH /pedidos/{id}/status` | Pedido não pago | 409 `TRANSICAO_STATUS_INVALIDA` |
| CT19 | Auditoria gerada | `GET /auditoria` | Pedido cancelado | 200 com `PEDIDO_CRIADO` e `PEDIDO_CANCELADO` |
| CT20 | Auditoria restrita | `GET /auditoria` | Token do gerente | 403 `ACESSO_NEGADO` |

Além dos CTs, a coleção cobre balcão pelo atendente, pagamento sem `Idempotency-Key` (400), timeout do gateway (503), entrega pelo atendente, cancelamento, fidelidade e consulta de dados pessoais.

## Banco de dados e migrations

As migrations são arquivos **SQL** (formato *Liquibase formatted SQL*) em `src/main/resources/db/changelog/changes/`, aplicados em ordem pelo Liquibase. Cada arquivo traz o DDL puro do PostgreSQL e as instruções de rollback.

| Arquivo | Conteúdo |
|---|---|
| `001-create-unidade.sql` … `013-create-auditoria-log.sql` | Uma tabela por arquivo, com chaves, índices e restrições (CHECK, UNIQUE, índice parcial e trigger de auditoria) |
| `014-create-outbox-evento.sql` | Tabelas da mensageria: `outbox_evento` e `notificacao_enviada` |
| `900-seed-dados-iniciais.sql` | Dados de demonstração (`context:seed`) |

Exemplo de migration:
```sql
--liquibase formatted sql

--changeset raizes-do-nordeste:006-create-estoque
CREATE TABLE estoque (
    id          BIGINT GENERATED BY DEFAULT AS IDENTITY,
    unidade_id  BIGINT  NOT NULL,
    produto_id  BIGINT  NOT NULL,
    quantidade  INTEGER NOT NULL DEFAULT 0,
    ...
    CONSTRAINT uk_estoque_unidade_produto UNIQUE (unidade_id, produto_id),
    CONSTRAINT ck_estoque_quantidade CHECK (quantidade >= 0)
);
--rollback DROP TABLE estoque;
```

O seed só é carregado quando `LIQUIBASE_CONTEXTS=seed` (padrão do `.env.example`). Em produção, deixe a variável vazia.

Para recriar o banco do zero:
```bash
docker compose down -v && docker compose up -d
./mvnw spring-boot:run
```

### Dados de demonstração (seed)

**Usuários** (senha de todos: `Senha@123`)

| ID | E-mail | Perfil | Unidade | Observação |
|---|---|---|---|---|
| 1 | `admin@raizes.example` | ADMIN | — (matriz) | Acesso a toda a rede |
| 2 | `gerente.recife@raizes.example` | GERENTE | 1 – Recife | |
| 3 | `atendente.recife@raizes.example` | ATENDENTE | 1 – Recife | Pedidos de balcão |
| 4 | `cozinha.recife@raizes.example` | COZINHA | 1 – Recife | Atualiza status de preparo |
| 5 | `gerente.sp@raizes.example` | GERENTE | 3 – São Paulo | Útil para testar acesso a outra unidade (403) |
| 6 | `maria@cliente.example` | CLIENTE | — | **Com** consentimento de fidelidade (acumula pontos) |
| 7 | `joao@cliente.example` | CLIENTE | — | **Sem** consentimento (não acumula pontos) |

**Unidades**

| ID | Unidade | Região | Cozinha |
|---|---|---|---|
| 1 | Raízes Recife - Boa Viagem | NORDESTE | COMPLETA |
| 2 | Raízes Fortaleza - Aldeota | NORDESTE | COMPLETA |
| 3 | Raízes São Paulo - Paulista | SUDESTE | REDUZIDA (sem itens que exigem cozinha completa) |

**Produtos e estoque.** São 10 produtos (tapiocas, cuscuz, baião de dois, salgado, bolo, suco, café e um sazonal), com preços diferentes por unidade. O estoque inicial é de 50 unidades por item, com exceções preparadas para os testes:

| Cenário | Dado |
|---|---|
| Estoque insuficiente (409) | **Bolo de Macaxeira** em Recife tem apenas **2** unidades |
| Produto esgotado | **Suco de Cajá** em Fortaleza tem **0** unidades |
| Produto sazonal fora do período | **Canjica Junina** só é vendida entre 01/06 e 31/07 |
| Produto indisponível na unidade | **Baião de Dois** não é vendido em São Paulo (cozinha reduzida) |

## Arquitetura

O projeto segue uma arquitetura em camadas com separação clara de responsabilidades:

```
src/main/java/br/com/raizesnordeste
├── domain/          Entidades, enums e regras de negócio (ex.: transições de status do pedido)
├── application/     Casos de uso que orquestram o fluxo (criar pedido, processar pagamento...)
├── infrastructure/  Persistência, mensageria, integração com gateway de pagamento (mock) e configurações
└── api/             Controllers REST, DTOs de request/response e tratamento de erros

src/main/resources
├── application.yml                     Configuração (lida de variáveis de ambiente)
└── db/changelog/                       Migrations do Liquibase (SQL)
```

![Arquitetura](docs/diagramas/arquitetura.png)

O domínio não depende de framework web nem do gateway: o pagamento passa pela porta `GatewayPagamento` (camada de aplicação), implementada por `GatewayPagamentoMock` na infraestrutura. Trocar o mock por um provedor real exige apenas uma nova implementação dessa interface.

## Diagramas

Todos os diagramas estão em [`docs/diagramas/`](docs/diagramas/), com a fonte PlantUML (`.puml`) e as versões renderizadas em PNG e SVG.

| Diagrama | Arquivo | Conteúdo |
|---|---|---|
| Casos de uso | [`casos-de-uso.png`](docs/diagramas/casos-de-uso.png) | Atores (Cliente, Atendente, Cozinha, Gerente, Admin, Gateway) e casos de uso; Fluxo A destacado |
| Classes do domínio | [`classes-dominio.png`](docs/diagramas/classes-dominio.png) | Entidades, enums e métodos com as regras de negócio |
| Sequência do Fluxo A | [`sequencia-fluxo-a.png`](docs/diagramas/sequencia-fluxo-a.png) | Pedido → Pagamento (mock) → Status, com recusa, timeout e idempotência |
| Estados | [`estados-pedido.png`](docs/diagramas/estados-pedido.png) | Máquinas de estado do pedido e do pagamento |
| Arquitetura | [`arquitetura.png`](docs/diagramas/arquitetura.png) | Camadas e dependências |
| DER | [`der.png`](docs/diagramas/der.png) | Tabelas, chaves e relacionamentos (igual às migrations) |

### Casos de uso

![Casos de uso](docs/diagramas/casos-de-uso.png)

A descrição detalhada dos casos críticos do Fluxo A (**Realizar pedido**, **Solicitar pagamento** e **Atualizar status**) está em [`docs/casos-de-uso.md`](docs/casos-de-uso.md). Ela inclui pré e pós-condições, fluxo principal, fluxos alternativos, exceções e regras de negócio.

### Sequência do Fluxo A

![Sequência do Fluxo A](docs/diagramas/sequencia-fluxo-a.png)

### Estados do pedido e do pagamento

![Estados](docs/diagramas/estados-pedido.png)

### Classes do domínio

![Classes do domínio](docs/diagramas/classes-dominio.png)

## Modelo de dados

![DER](docs/diagramas/der.png)

Fonte editável em [`docs/diagramas/der.puml`](docs/diagramas/der.puml) (PlantUML).

| Área | Tabelas |
|---|---|
| Rede / Unidades | `unidade`, `produto`, `cardapio_unidade`, `estoque`, `movimentacao_estoque` |
| Usuários / LGPD | `usuario`, `consentimento`, `fidelidade_movimento` |
| Pedidos / Pagamentos | `pedido`, `item_pedido`, `pedido_status_historico`, `pagamento` |
| Auditoria | `auditoria_log` |
| Mensageria | `outbox_evento`, `notificacao_enviada` |

## Endpoints

| Método | Rota | Acesso | Descrição |
|---|---|---|---|
| POST | `/auth/login` | Público | Autentica e retorna o token JWT |
| POST | `/usuarios` | Público | Cadastra um cliente (com consentimento opcional de fidelidade) |
| GET | `/usuarios/me` | Autenticado | Dados do usuário logado |
| GET / POST | `/usuarios/me/consentimentos` | Autenticado | Histórico e nova decisão (conceder ou revogar) |
| DELETE | `/usuarios/me` | CLIENTE | Exclui a própria conta (anonimização) |
| GET | `/usuarios/{id}` | ADMIN | Consulta dados pessoais (auditada) |
| POST | `/usuarios/{id}/anonimizacao` | ADMIN | Anonimiza um cliente a pedido do titular |
| GET | `/fidelidade/saldo` | CLIENTE | Saldo de pontos e valor disponível |
| GET | `/fidelidade/extrato?page=&limit=` | CLIENTE | Créditos, resgates e estornos |
| GET | `/auditoria?acao=&entidade=&entidadeId=&usuarioId=&de=&ate=&page=&limit=` | ADMIN | Trilha de auditoria |
| GET | `/unidades?page=&limit=` | Público | Unidades ativas (paginado) |
| GET | `/unidades/{id}` | Público | Detalhe da unidade |
| POST / PUT / DELETE | `/unidades`, `/unidades/{id}` | ADMIN | Cadastra, atualiza e desativa unidades |
| GET | `/produtos?categoria=&page=&limit=` | Público | Catálogo da rede (paginado) |
| GET | `/produtos/{id}` | Público | Detalhe do produto |
| POST / PUT / DELETE | `/produtos`, `/produtos/{id}` | ADMIN | Cadastra, atualiza e desativa produtos |
| GET | `/unidades/{id}/cardapio?data=` | Público | Cardápio vendável da unidade na data (padrão: hoje) |
| POST | `/unidades/{id}/cardapio` | ADMIN ou GERENTE da unidade | Inclui produto com preço local |
| PUT / DELETE | `/unidades/{id}/cardapio/{produtoId}` | ADMIN ou GERENTE da unidade | Altera preço/ativo ou retira o item |
| GET | `/unidades/{id}/estoque?page=&limit=` | ADMIN ou funcionário da unidade | Saldo de estoque por produto |
| POST | `/unidades/{id}/estoque/movimentacoes` | ADMIN ou GERENTE da unidade | Lança entrada, saída ou ajuste de inventário (auditado) |
| GET | `/unidades/{id}/estoque/movimentacoes?produtoId=&page=&limit=` | ADMIN ou GERENTE da unidade | Histórico de movimentações |
| POST | `/pedidos` | CLIENTE, ATENDENTE, GERENTE, ADMIN | Cria pedido em qualquer canal (`canalPedido` obrigatório) |
| GET | `/pedidos?canalPedido=&status=&unidadeId=&page=&limit=` | Autenticado | Lista pedidos conforme o perfil |
| GET | `/pedidos/{id}` | Autenticado | Detalhe com itens e linha do tempo de status |
| POST | `/pedidos/{id}/cancelar` | CLIENTE, ATENDENTE, GERENTE, ADMIN | Cancela, devolve os itens ao estoque e estorna o pagamento aprovado |
| PATCH | `/pedidos/{id}/status` | COZINHA, ATENDENTE, GERENTE, ADMIN | Avança para `EM_PREPARO`, `PRONTO` ou `ENTREGUE` |
| POST | `/pedidos/{id}/pagamentos` | CLIENTE, ATENDENTE, GERENTE, ADMIN | Solicita pagamento ao gateway mock (header `Idempotency-Key`) |
| GET | `/pedidos/{id}/pagamentos` | Autenticado | Tentativas de pagamento do pedido |
| GET | `/painel` | Público (demonstração) | Pedidos na cozinha (número, canal, status e itens) e últimas mensagens dos brokers |
| GET | `/painel/stream` | Público (demonstração) | As mesmas informações ao vivo, via Server-Sent Events |

A documentação completa, com exemplos de request/response e códigos de status, está no Swagger.

### Regras do catálogo e do cardápio

- O produto pertence ao catálogo padronizado da rede. O preço é definido por unidade no cardápio.
- O cardápio só mostra itens ativos, dentro do período sazonal (ex.: Canjica Junina de 01/06 a 31/07) e compatíveis com a cozinha da unidade. Produto que exige cozinha completa não pode ser incluído em unidade de cozinha reduzida (409 `PRODUTO_INCOMPATIVEL_COM_UNIDADE`).
- O campo `disponivel` indica se há saldo no estoque da unidade.
- O GERENTE só gerencia o cardápio da própria unidade (claim `unidadeId` do token). Em outra unidade recebe 403.
- Exclusões são lógicas (`ativa`/`ativo = false`), preservando o histórico de pedidos.

### Regras do estoque

- Cada unidade tem estoque próprio. Todo item de cardápio tem um registro de estoque, mesmo zerado.
- Lançamentos manuais: `ENTRADA` e `SAIDA` informam a quantidade movimentada; `AJUSTE` informa o saldo contado no inventário e o sistema registra a diferença. O motivo é obrigatório.
- `VENDA` e `ESTORNO_VENDA` são gerados automaticamente pelos pedidos e não podem ser lançados à mão (422).
- O saldo nunca fica negativo: a API devolve 409 `ESTOQUE_INSUFICIENTE` e o banco reforça com `CHECK (quantidade >= 0)`.
- A linha do estoque é bloqueada durante a movimentação (`SELECT ... FOR UPDATE`) e a coluna `versao` aplica lock otimista, evitando que dois acessos simultâneos leiam o mesmo saldo.
- Toda movimentação manual grava em `auditoria_log` o usuário, o saldo anterior e o atual, o motivo, o IP e o `requestId`.

### Regras dos pedidos

- **Multicanal:** `canalPedido` (`APP`, `TOTEM`, `BALCAO`, `PICKUP`, `WEB`) é obrigatório na criação (422 se ausente ou inválido), fica gravado no pedido e pode ser usado como filtro na listagem.
- Preços e total são calculados no servidor a partir do cardápio da unidade; o cliente envia só produto e quantidade. Produto repetido é somado na mesma linha.
- Só entram produtos ativos no cardápio da unidade, dentro do período sazonal e compatíveis com a cozinha (409 `PRODUTO_INDISPONIVEL_NA_UNIDADE`). A unidade precisa estar ativa e dentro do horário de funcionamento (409 `UNIDADE_FECHADA`).
- O estoque é baixado na mesma transação da criação. Se faltar qualquer item, nada é gravado (409 `ESTOQUE_INSUFICIENTE`). As linhas de estoque são bloqueadas sempre na mesma ordem para evitar deadlock entre pedidos simultâneos.
- Quem pode o quê:
  - **CLIENTE:** cria pedidos para si (não usa `BALCAO`), vê só os próprios (o pedido de outro cliente retorna 404, sem revelar que existe) e cancela antes do pagamento.
  - **ATENDENTE/GERENTE:** atuam só na própria unidade, podem identificar o cliente com `clienteId` e cancelam até o início do preparo.
  - **COZINHA:** consulta os pedidos da unidade.
  - **ADMIN:** acessa todas as unidades.
- Status: `AGUARDANDO_PAGAMENTO → PAGO → EM_PREPARO → PRONTO → ENTREGUE`, com `CANCELADO` permitido antes do preparo. Cada mudança fica em `pedido_status_historico`; transição fora do fluxo retorna 409 `TRANSICAO_STATUS_INVALIDA`.
- O cancelamento devolve os itens ao estoque (`ESTORNO_VENDA`). Criação e cancelamento são registrados na auditoria.

### Pagamento (mock) e status

O sistema não processa pagamentos: ele solicita a autorização a um gateway externo e registra a resposta. A interface `GatewayPagamento` isola o provedor; nesta entrega a implementação é `GatewayPagamentoMock`, determinística, que não recebe nem armazena dados de cartão.

```bash
curl -X POST http://localhost:8080/pedidos/1/pagamentos \
  -H "Authorization: Bearer <token>" \
  -H "Idempotency-Key: $(uuidgen)" \
  -H "Content-Type: application/json" \
  -d '{"simulacao": "APROVAR"}'
```

| Situação | Resposta | Efeito |
|---|---|---|
| Aprovado (padrão ou `"simulacao": "APROVAR"`) | 201, pagamento `APROVADO` | Pedido passa a `PAGO` |
| Recusado (`"simulacao": "RECUSAR"`) | 201, pagamento `RECUSADO` com a mensagem da operadora | Pedido continua `AGUARDANDO_PAGAMENTO`; nova tentativa com outra chave |
| Gateway não responde (`"simulacao": "TIMEOUT"`) | 503 `GATEWAY_INDISPONIVEL` | Tentativa fica `ERRO`; reenvie com a **mesma** chave |
| Mesma `Idempotency-Key` de tentativa concluída | 200 com header `Idempotent-Replayed: true` | Devolve o resultado original, sem nova cobrança |
| Chave já usada em outro pedido | 409 `IDEMPOTENCY_KEY_REUTILIZADA` | — |
| Pedido que não aguarda pagamento | 409 `PEDIDO_NAO_AGUARDA_PAGAMENTO` | — |

Garantias contra cobrança duplicada: a `Idempotency-Key` é única no banco, um índice único parcial permite no máximo um pagamento `APROVADO` por pedido e o pedido fica bloqueado durante a solicitação.

Após o pagamento, o status avança por `PATCH /pedidos/{id}/status`:

| Novo status | Quem aplica |
|---|---|
| `EM_PREPARO`, `PRONTO` | COZINHA, GERENTE, ADMIN |
| `ENTREGUE` | ATENDENTE, GERENTE, ADMIN |

`PAGO` só é definido pela confirmação do pagamento (o histórico registra a mudança sem usuário, como ação do sistema) e `CANCELADO` só pelo endpoint de cancelamento (422 se enviado aqui). Cancelar um pedido `PAGO` estorna o pagamento no gateway; se o estorno falhar, o cancelamento inteiro é desfeito. Pagamentos, estornos e mudanças de status são registrados na auditoria.

### Mensageria

Cada mudança relevante no pedido vira um evento. O **Kafka** guarda o que aconteceu e pode ser lido por vários consumidores; o **RabbitMQ** distribui o trabalho de notificar o cliente, uma tarefa por vez.

```
pedido/pagamento → outbox_evento → Kafka (raizes.pedidos.eventos) ─┬→ painel da cozinha
  (mesma transação)    (relay)                                     └→ roteador → RabbitMQ → worker de notificações
```

| Etapa | Como funciona |
|---|---|
| Outbox | O evento é gravado na mesma transação da operação. Se ela falha, o evento também é desfeito; se o Kafka estiver fora, o evento espera na tabela |
| Publicação | O relay lê os pendentes a cada 500 ms, em ordem, e só marca como publicado após a confirmação do Kafka. `FOR UPDATE SKIP LOCKED` evita que duas instâncias publiquem o mesmo lote |
| Ordem | A chave da mensagem é o ID do pedido: os eventos de um pedido ficam na mesma partição (o tópico tem 3) |
| Painel da cozinha | Ao iniciar, relê o tópico desde o começo e reconstrói os pedidos em andamento |
| Notificações | O roteador escolhe a fila pelo canal do pedido, e o worker faz o envio (simulado) |

**Eventos publicados:** `PEDIDO_CRIADO`, `PEDIDO_PAGO`, `PAGAMENTO_RECUSADO`, `PEDIDO_EM_PREPARO`, `PEDIDO_PRONTO`, `PEDIDO_ENTREGUE` e `PEDIDO_CANCELADO`. Geram notificação: pedido pago, pagamento recusado, pedido pronto e pedido cancelado.

| Canal do pedido | Fila no RabbitMQ | Notificação |
|---|---|---|
| `APP` | `notificacoes.push` | Push |
| `WEB`, `PICKUP` | `notificacoes.email` | E-mail |
| `TOTEM`, `BALCAO` | `notificacoes.painel` | Chamada no painel da loja |

**Falhas e repetições:**
- Uma notificação que falha espera 5 segundos em `notificacoes.retry` e volta para a fila de origem.
- Após 3 tentativas, ela vai para `notificacoes.dlq`, com a fila de origem, o motivo e o número de tentativas nos headers.
- A entrega é *at-least-once*: a mesma mensagem pode chegar mais de uma vez. O worker consulta `notificacao_enviada` pelo ID do evento e descarta a repetida.

**Para ver funcionando:** abra http://localhost:8080/painel.html e use os botões para simular pedidos por canal, um pagamento recusado ou uma rajada de 10 pedidos. O painel mostra os pedidos e cada mensagem que passa pelos brokers. Como é público, não exibe dados do cliente nem valores. Com a taxa de falha padrão (30%), os retries aparecem em poucos pedidos; para ver a DLQ sempre, use `NOTIFICACOES_TAXA_FALHA=1`.

### Fidelidade

- 1 ponto por real efetivamente pago (centavos desprezados), creditado quando o pagamento é aprovado.
- Resgate na criação do pedido com `"pontosResgatar"`: múltiplos de 100, cada 100 pontos valem R$ 5,00 e o desconto não passa de 50% do pedido (422). Saldo insuficiente retorna 409 `PONTOS_INSUFICIENTES`.
- Só participa quem tem consentimento `FIDELIDADE` vigente (409 `CONSENTIMENTO_FIDELIDADE_AUSENTE`). Sem ele, nenhum ponto é gerado.
- O saldo é a soma do extrato (`fidelidade_movimento`). O cancelamento lança um `ESTORNO` que devolve os pontos resgatados e retira os creditados naquele pedido.

### LGPD

| Dado | Finalidade | Base legal | Observação |
|---|---|---|---|
| Nome, e-mail, senha (hash BCrypt) | Conta e autenticação | Execução de contrato (art. 7º, V) | A senha nunca é armazenada nem devolvida |
| Telefone | Contato sobre o pedido | Execução de contrato | Opcional |
| Data de nascimento | Segmentação do programa de fidelidade | Consentimento (art. 7º, I) | Só aceita com consentimento; apagada na revogação |
| Pedidos e pagamentos | Venda e obrigações fiscais | Obrigação legal (art. 7º, II) | Mantidos após a anonimização, sem identificação |
| IP e `requestId` na auditoria | Segurança e rastreabilidade | Legítimo interesse (art. 7º, IX) | Auditoria somente inserção |

- **Consentimento:** cada concessão ou revogação é um novo registro com data, versão do termo e IP (`consentimento`), consultável em `/usuarios/me/consentimentos`.
- **Minimização:** o token JWT não carrega dados pessoais; os logs registram apenas IDs.
- **Eliminação:** `DELETE /usuarios/me` (ou `POST /usuarios/{id}/anonimizacao` pelo ADMIN) substitui nome, e-mail, telefone e data de nascimento, revoga os consentimentos e invalida imediatamente os tokens já emitidos.
- **Acesso a dados pessoais:** a consulta de um usuário pelo ADMIN grava `DADOS_PESSOAIS_CONSULTADOS` na auditoria.

### Auditoria

Ações sensíveis são gravadas em `auditoria_log` na mesma transação da operação (se a operação falha, o registro também é desfeito), com usuário, IP, `requestId` e detalhes em JSON. A tabela é somente inserção: um trigger no banco bloqueia `UPDATE` e `DELETE`.

| Entidade | Ações registradas |
|---|---|
| `PEDIDO` | `PEDIDO_CRIADO`, `PEDIDO_STATUS_ALTERADO`, `PEDIDO_CANCELADO` |
| `PAGAMENTO` | `PAGAMENTO_APROVADO`, `PAGAMENTO_RECUSADO`, `PAGAMENTO_ERRO`, `PAGAMENTO_ESTORNADO` |
| `ESTOQUE` | `ESTOQUE_ENTRADA`, `ESTOQUE_SAIDA`, `ESTOQUE_AJUSTE` |
| `USUARIO` | `CONSENTIMENTO_CONCEDIDO`, `CONSENTIMENTO_REVOGADO`, `DADOS_PESSOAIS_CONSULTADOS`, `USUARIO_ANONIMIZADO` |

```bash
curl "http://localhost:8080/auditoria?entidade=PEDIDO&acao=PEDIDO_CANCELADO&de=2026-12-01" \
  -H "Authorization: Bearer <token do admin>"
```

O `requestId` de cada registro é o mesmo devolvido no header `X-Request-Id` e gravado nos logs, o que liga a resposta da API, o log e a auditoria.

### Paginação

As listagens aceitam `?page=` (a partir de 1, padrão 1) e `?limit=` (1 a 100, padrão 20). Valores fora do intervalo retornam 422.

```json
{ "itens": [ ... ], "page": 1, "limit": 20, "totalItens": 10, "totalPaginas": 1 }
```

### Como obter e usar o token

```bash
curl -X POST http://localhost:8080/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "maria@cliente.example", "senha": "Senha@123"}'
```

Resposta:
```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiJ9...",
  "tokenType": "Bearer",
  "expiresIn": 3600,
  "usuario": { "id": 6, "nome": "Maria Cliente", "perfil": "CLIENTE" }
}
```

Envie o token nas rotas protegidas:
```bash
curl http://localhost:8080/usuarios/me -H "Authorization: Bearer <accessToken>"
```

No Swagger, clique em **Authorize** e cole o `accessToken`.

O token contém apenas o id do usuário, o perfil e a unidade (para funcionários). Nome, e-mail e outros dados pessoais não são incluídos (minimização, LGPD).

## Padrão de erro

Todas as falhas da API retornam o mesmo formato JSON:

```json
{
  "error": "VALIDACAO",
  "message": "Um ou mais campos são inválidos.",
  "details": [{ "field": "email", "issue": "E-mail inválido" }],
  "timestamp": "2026-12-05T12:00:00Z",
  "path": "/usuarios",
  "requestId": "3f1c2a9e-5b7d-4c1e-9a2b-8d6f0e4c7a11"
}
```

O `requestId` também é devolvido no header `X-Request-Id` e aparece nos logs da aplicação, o que permite rastrear uma falha de ponta a ponta. O cliente pode enviar o próprio `X-Request-Id`.

| HTTP | `error` | Quando ocorre |
|---|---|---|
| 400 | `REQUISICAO_INVALIDA` | JSON malformado ou corpo ausente |
| 400 | `PARAMETRO_INVALIDO` / `PARAMETRO_AUSENTE` | Parâmetro de rota, query ou header inválido ou ausente |
| 401 | `NAO_AUTENTICADO` | Requisição sem token |
| 401 | `TOKEN_INVALIDO` | Token inválido, expirado ou de usuário anonimizado/inativo |
| 401 | `CREDENCIAIS_INVALIDAS` | E-mail ou senha incorretos no login |
| 403 | `ACESSO_NEGADO` | Perfil sem permissão para a operação ou gerente atuando em outra unidade |
| 404 | `RECURSO_NAO_ENCONTRADO` | Recurso ou rota inexistente |
| 405 | `METODO_NAO_SUPORTADO` | Método HTTP não aceito na rota |
| 409 | `ESTOQUE_INSUFICIENTE`, `PONTOS_INSUFICIENTES`, `CONSENTIMENTO_FIDELIDADE_AUSENTE`, `USUARIO_JA_ANONIMIZADO`, `PEDIDO_NAO_AGUARDA_PAGAMENTO`, `IDEMPOTENCY_KEY_REUTILIZADA`, `PRODUTO_INDISPONIVEL_NA_UNIDADE`, `UNIDADE_FECHADA`, `TRANSICAO_STATUS_INVALIDA`, `CANCELAMENTO_NAO_PERMITIDO`, `CONFLITO_CONCORRENCIA`, `EMAIL_JA_CADASTRADO`, `PRODUTO_JA_CADASTRADO`, `PRODUTO_JA_NO_CARDAPIO`, `PRODUTO_INCOMPATIVEL_COM_UNIDADE` e demais regras de negócio | Conflito com uma regra de negócio |
| 503 | `GATEWAY_INDISPONIVEL` | Gateway de pagamento não respondeu no tempo limite |
| 422 | `VALIDACAO` | Campo obrigatório ausente, formato inválido ou valor de enum inexistente (`details` indica o campo) |
| 500 | `ERRO_INTERNO` | Falha inesperada (detalhes apenas no log, nunca na resposta) |
