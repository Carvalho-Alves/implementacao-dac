# Implementação DAC — SAGA Coreografado + Outbox Pattern

## Tecnologias

- Java 17 + Spring Boot 3.2.0
- H2 (banco relacional em memória)
- MongoDB Atlas (evento de domínio)
- Maven

## Como executar

```powershell
$env:PATH += ";$(pwd)\apache-maven-3.9.5\bin"; mvn spring-boot:run
```

A aplicação sobe na porta **8080**.

---

## Endpoints e corpos JSON

### 1. Criar usuário — `POST /users`

```json
{
  "name": "Cicero Teste",
  "email": "cicero.teste@ifpb.edu.br"
}
```

### 2. Listar todos os usuários — `GET /users`

> Sem corpo.

### 3. Buscar usuário por ID — `GET /users/{id}`

> Sem corpo. Substitua `{id}` pelo ID retornado na criação.

### 4. Atualizar usuário — `PUT /users/{id}`

```json
{
  "name": "Cicero Atualizado",
  "email": "cicero.novo@ifpb.edu.br"
}
```

> Substitua `{id}` pelo ID do usuário.

### 5. Deletar usuário — `DELETE /users/{id}`

> Sem corpo. Substitua `{id}` pelo ID do usuário.

### 6. Listar eventos do Outbox — `GET /users/outbox`

> Sem corpo. Retorna todos os registros da tabela `outbox_event`.

---

## Testando a compensação do SAGA (simulação de falha no MongoDB)

Use o nome `FAIL_MONGO` para forçar a falha proposital e acionar a compensação:

### `POST /users` — forçar rollback SAGA

```json
{
  "name": "FAIL_MONGO",
  "email": "falha.saga@teste.com"
}
```

**Fluxo esperado:**
1. Usuário é persistido no H2.
2. Evento `USER_CREATED` é gravado na tabela `outbox_event` com status `PENDING`.
3. O `SagaOutboxWorker` (polling a cada 5 s) detecta `FAIL_MONGO` e simula erro no MongoDB.
4. A compensação é executada: usuário deletado do H2 e evento marcado como `FAILED`.
5. Consulte `GET /users/outbox` para confirmar o status `FAILED`.

---

## Fluxo normal (happy path)

1. `POST /users` → usuário criado no H2, evento `PENDING` no outbox.
2. Worker processa → evento enviado ao MongoDB Atlas → status `PROCESSED`.
3. `GET /users/outbox` → evento com status `PROCESSED`.

> **Atenção:** para o happy path funcionar, o IP da máquina deve estar na whitelist do MongoDB Atlas.
