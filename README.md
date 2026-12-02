# Raízes do Nordeste — API Back-End

API REST multicanal (App, Totem, Balcão, Pick-up e Web) para a rede de lanchonetes **Raízes do Nordeste**. Ela cobre cardápio e estoque por unidade, pedidos, integração com um gateway de pagamento (simulado), programa de fidelidade com consentimento (LGPD) e auditoria de operações sensíveis.

> Projeto Multidisciplinar — Trilha Back-End.

## Links

| Recurso | Endereço |
|---|---|
| Repositório | https://github.com/ramontrndd/raizes-do-nordeste |
| Swagger UI (local) | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON (local) | http://localhost:8080/v3/api-docs |
| Health check (local) | http://localhost:8080/actuator/health |
| Coleção Postman | `postman/` *(em construção)* |
| DER | [`docs/diagramas/der.png`](docs/diagramas/der.png) |

## Status do projeto

- [x] Estrutura do projeto (Spring Boot 4, camadas, Docker Compose, Liquibase)
- [x] Segurança base (JWT stateless, BCrypt) e documentação OpenAPI
- [x] Modelo de dados (DER)
- [ ] Migrations do banco e dados iniciais (seed)
- [ ] Padrão de erro da API
- [ ] Autenticação e cadastro de usuários
- [ ] Unidades, produtos e cardápio por unidade
- [ ] Estoque por unidade
- [ ] Pedidos (multicanal)
- [ ] Pagamento (mock) e atualização de status
- [ ] Fidelidade e consentimento (LGPD)
- [ ] Auditoria
- [ ] Coleção Postman e plano de testes

## Tecnologias

| Camada | Tecnologia |
|---|---|
| Linguagem | Java 21 |
| Framework | Spring Boot 4.2 (Web MVC, Data JPA, Validation, Security, Actuator) |
| Banco de dados | PostgreSQL 17 |
| Versionamento do banco | Liquibase |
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
| `LIQUIBASE_CONTEXTS` | `seed` | `seed` carrega os dados iniciais de demonstração |

### 3. Subir o banco de dados
```bash
docker compose up -d
```

### 4. Iniciar a API
```bash
./mvnw spring-boot:run
```
As migrations do Liquibase rodam automaticamente na inicialização, então não é preciso criar tabelas manualmente.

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
Os testes de integração sobem um PostgreSQL real com **Testcontainers** (é preciso ter o Docker rodando). Sem Docker, esses testes são ignorados automaticamente.

## Arquitetura

O projeto segue uma arquitetura em camadas com separação clara de responsabilidades:

```
src/main/java/br/com/raizesnordeste
├── domain/          Entidades, enums e regras de negócio (ex.: transições de status do pedido)
├── application/     Casos de uso que orquestram o fluxo (criar pedido, processar pagamento...)
├── infrastructure/  Persistência, integração com gateway de pagamento (mock) e configurações
└── api/             Controllers REST, DTOs de request/response e tratamento de erros

src/main/resources
├── application.yml                     Configuração (lida de variáveis de ambiente)
└── db/changelog/                       Migrations do Liquibase
```

## Modelo de dados

![DER](docs/diagramas/der.png)

Fonte editável em [`docs/diagramas/der.puml`](docs/diagramas/der.puml) (PlantUML).

| Área | Tabelas |
|---|---|
| Rede / Unidades | `unidade`, `produto`, `cardapio_unidade`, `estoque`, `movimentacao_estoque` |
| Usuários / LGPD | `usuario`, `consentimento`, `fidelidade_movimento` |
| Pedidos / Pagamentos | `pedido`, `item_pedido`, `pedido_status_historico`, `pagamento` |
| Auditoria | `auditoria_log` |

## Padrão de erro

*(Em implementação.)* Todas as falhas da API vão retornar o mesmo formato JSON:

```json
{
  "error": "ESTOQUE_INSUFICIENTE",
  "message": "Não há quantidade suficiente para um ou mais itens.",
  "details": [{ "field": "itens[0].quantidade", "issue": "Disponível: 1" }],
  "timestamp": "2026-02-05T12:00:00Z",
  "path": "/pedidos",
  "requestId": "3f1c2a9e-..."
}
```
