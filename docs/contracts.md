# Contratos de Mensageria & Topologia RabbitMQ — Email-Sender (`docs/contracts.md`)

Este documento define o **contrato oficial de integração** entre os sistemas produtores (`Auth.Api`, `Fin-API`, `SmartApi` e futuros serviços) e o `email-sender`.

---

## 1. Matriz de Responsabilidades no RabbitMQ

A regra de arquitetura adotada no ecossistema é:

> **Produtores conhecem apenas a Exchange e a Routing Key. O `email-sender` (consumidor) é o único dono da sua Queue, Binding e DLX/DLQ.**

| Recurso | Dono / Responsável | Padrão Adotado | Observação |
| :--- | :--- | :--- | :--- |
| **Exchange Principal** | Contrato Compartilhado (Infra / declaração idempotente) | `email.exchange` (tipo **`topic`**, `durable=true`) | Produtores publicam exclusivamente nesta exchange. |
| **Routing Key (Publicação)** | Produtor | `email.send.<sistema>` (ex.: `email.send.auth-api`, `email.send.fin-api`) | Permite roteamento e observabilidade por origem. |
| **Binding (Consumo)** | `email-sender` | `email.send.#` | Captura todos os eventos de envio de qualquer sistema. |
| **Queue Principal** | `email-sender` | `${EMAIL_QUEUE}` (durável, `queue-name-group-only: true`) | Nenhum produtor deve declarar ou referenciar o nome da fila. |
| **DLX / DLQ** | `email-sender` | `${EMAIL_DLX}` -> `${EMAIL_DLQ}` (`republish-to-dlq: true`) | Mensagens que falham após `max-attempts: 4` são republicadas com headers `x-exception-*`. |

---

## 2. Contrato Alvo do Evento — `EmailEvent` v1.0 (Pure Relay — Issue #7)

> **Decisão Arquitetural:** O `email-sender` opera no modelo **Pure Relay** — ele não renderiza templates específicos de sistemas consumidores. Cada produtor envia o HTML pronto (`htmlBody`) e opcionalmente a versão texto puro (`textBody`).

### Schema JSON (`content-type: application/json`)

```json
{
  "eventId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
  "schemaVersion": "1.0",
  "sourceService": "auth-api",
  "to": "usuario@exemplo.com",
  "subject": "Redefinição de Senha",
  "htmlBody": "<h1>Olá, Jovane</h1><p>Clique no link para redefinir sua senha...</p>",
  "textBody": "Olá, Jovane. Acesse o link para redefinir sua senha...",
  "sensitive": true,
  "metadata": {
    "userId": "123",
    "correlationId": "abc-987"
  }
}
```

### Detalhamento dos Campos

| Campo | Tipo | Obrigatório | Regra / Finalidade |
| :--- | :--- | :---: | :--- |
| `eventId` | `string` (UUID) | **Sim** | Chave única de **idempotência** e rastreabilidade (MDC/Loki + `UNIQUE(event_id)` no PostgreSQL). Reentregas com o mesmo `eventId` já enviado não disparam segundo e-mail. |
| `schemaVersion` | `string` | **Sim** | Versão do contrato (ex.: `"1.0"`). |
| `sourceService` | `string` | **Sim** | Identificador do sistema produtor (ex.: `auth-api`, `fin-api`, `smart-api`). Usado em logs (Loki), filtros da UI e métricas. |
| `to` | `string` (e-mail) | **Sim** | Endereço do destinatário (validado com `@Email`). |
| `subject` | `string` | **Sim** | Assunto do e-mail. |
| `htmlBody` | `string` | **Sim** | Conteúdo HTML completo pronto para envio. |
| `textBody` | `string` | Não | Alternativa em texto puro (fallback para clientes que não renderizam HTML). |
| `sensitive` | `boolean` | **Sim** (default `false`) | Se `true` (ex.: reset de senha, códigos 2FA/OTP), o `email-sender` **não persiste** `htmlBody` no PostgreSQL, impedindo visualização do conteúdo e reenvio manual pela futura interface administrativa. |
| `metadata` | `object` (`Map<String, Object>`) | Não | Metadados auxiliares livres (sem dados sensíveis) para auditoria e correlação. |

---

## 3. Contrato Legado (Em Remoção na Issue #7)

> **Atenção:** Este é o contrato presente no código atual antes da conclusão da **Issue #7**. Não adote este formato em novos sistemas produtores.

```json
{
  "eventId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
  "type": "RESET",
  "to": "usuario@exemplo.com",
  "subject": "Redefinição de Senha",
  "body": "Seu link de acesso é...",
  "metadata": {
    "userId": "123"
  }
}
```

---

## 4. Contrato de Webhook — Resend (`POST /webhooks/resend`)

Recebe notificações de ciclo de vida enviadas pelo Resend:

```json
{
  "type": "email.delivered",
  "data": {
    "email_id": "re_123456789",
    "bounce_type": null,
    "reason": null
  }
}
```

- **Eventos suportados:** `email.delivered` -> `DELIVERED`, `email.bounced` -> `FAILED` (e futura entrada em Suppression List na Issue #10), `email.complained` -> `COMPLAINED`.
- **Segurança (Issue #8):** Validação obrigatória dos headers Svix (`svix-id`, `svix-timestamp`, `svix-signature`).
