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

## 2. Contrato Ativo do Evento — `EmailEvent` v1.0 (Pure Relay)

> **Decisão Arquitetural:** O `email-sender` opera no modelo **Pure Relay** — ele não renderiza templates específicos de sistemas consumidores. Cada produtor envia o HTML pronto (`htmlBody`) e opcionalmente `textBody`, `fromName` e `replyTo`.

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
  "fromName": "AuthSystem",
  "replyTo": "suporte@exemplo.com",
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
| `eventId` | `string` (UUID) | **Sim** | Chave única de **idempotência** e rastreabilidade (MDC/Loki + `UNIQUE(event_id)` no PostgreSQL). |
| `schemaVersion` | `string` | **Sim** | Versão do contrato (ex.: `"1.0"`). |
| `sourceService` | `string` | **Sim** | Identificador do sistema produtor (ex.: `auth-api`, `fin-api`, `smart-api`). Usado em logs (MDC/Loki), filtros da UI e métricas. |
| `to` | `string` (e-mail) | **Sim** | Endereço único do destinatário (validado via `@Email`). Garante rastreamento 1:1 no banco e webhooks. |
| `subject` | `string` | **Sim** | Assunto do e-mail. |
| `htmlBody` | `string` | **Sim** | Conteúdo HTML completo pronto para envio. |
| `textBody` | `string` | Não | Alternativa em texto puro (`multipart/alternative` no SMTP e campo `text` no Resend). |
| `fromName` | `string` | Não | Nome de exibição do remetente (ex.: `"FinControl"` -> `"FinControl <noreply@seudominio.com>"`). Fallback: `"Email Service"`. O domínio verificado permanece fixo no `email-sender`. |
| `replyTo` | `string` (e-mail) | Não | Endereço opcional de resposta (validado via `@Email` quando preenchido). |
| `sensitive` | `boolean` | **Sim** (default `false`) | Se `true` (ex.: reset de senha, códigos 2FA/OTP), o `email-sender` **não persiste** `htmlBody` no PostgreSQL (Issue #8), impedindo visualização do corpo e reenvio manual pela futura UI. |
| `metadata` | `object` (`Map<String, Object>`) | Não | Metadados auxiliares livres (sem dados sensíveis) para auditoria e correlação. |

> **Validação:** Payloads que violarem qualquer regra do Bean Validation (`@NotBlank`, `@Email`) lançam `NonRetryableEmailException`, registram status `FAILED` e seguem direto para a DLQ sem retry.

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
