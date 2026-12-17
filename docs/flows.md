# Mapeamento de Fluxos e Arquitetura — Email-Sender (`docs/flows.md`)

Este documento detalha os fluxos reais implementados na branch `preview` do `email-sender` e os fluxos-alvo definidos no roadmap de evolução (Issues [#5](https://github.com/JovanneSousa/email-sender/issues/5) a [#10](https://github.com/JovanneSousa/email-sender/issues/10)).

---

## 1. Visão Arquitetural Geral

```mermaid
flowchart LR
    P1["Auth.Api (.NET)"] -->|publish: exchange + routingKey| EX["RabbitMQ Exchange (topic)\nemail.exchange"]
    P2["Fin-API (.NET)"] -->|publish: exchange + routingKey| EX
    P3["SmartApi (Java)"] -->|publish: exchange + routingKey| EX

    EX -->|binding: email.send.#| Q["Queue Durável\n(Dono: email-sender)"]
    Q --> Consumer["EmailStreamConsumer\n(Spring Cloud Stream)"]
    Consumer -->|falha após max-attempts| DLQ["DLX / DLQ\n(Dono: email-sender)"]

    Consumer --> Svc["IEmailService\n(ResendService ou EmailService)"]
    Svc -->|HTTPS| Resend["Resend API"]
    Svc -->|SMTP| Smtp["SMTP Server"]
    Svc --> Audit["EmailLogService"]
    Audit --> PG[(PostgreSQL\nAuditoria / Negócio)]

    Resend -->|POST /webhooks/resend| WH["ResendWebhookController"]
    WH --> Audit

    Consumer -.->|Logs Estruturados + MDC| Loki["Grafana Loki\n(Observabilidade)"]
    Svc -.->|Métricas| Prom["Actuator / Prometheus"]
```

---

## 2. Fluxo de Consumo Assíncrono (Spring Cloud Stream + Retry + DLQ)

**Entry point:** `EmailStreamConsumer.processEmail()` (`src/main/java/com/jovanne/email/infraestructure/consumer/config/EmailStreamConsumer.java`)

- **Binding:** `processEmail-in-0`
- **Destination (Exchange):** `${EMAIL_EXCHANGE}`
- **Group / Queue:** `${EMAIL_QUEUE}` com `queue-name-group-only: true`
- **Política de Retry:** `max-attempts: 4`, backoff inicial `5000ms`, multiplicador `2.0`, máximo `30000ms`
- **Dead-Letter:** `auto-bind-dlq: true`, `republish-to-dlq: true` para `${EMAIL_DLX}` / `${EMAIL_DLQ}` (`${EMAIL_DLQ_ROUTING_KEY}`)

```mermaid
sequenceDiagram
    participant Broker as RabbitMQ (Exchange -> Queue)
    participant Binder as Spring Cloud Stream Binder
    participant Consumer as EmailStreamConsumer
    participant Svc as IEmailService (Resend / SMTP)
    participant DB as PostgreSQL
    participant DLQ as Dead Letter Queue

    Broker->>Binder: Entrega mensagem JSON (EmailEvent)
    Binder->>Consumer: processEmail(Message<EmailEvent>)
    Consumer->>Consumer: Extrai DELIVERY_ATTEMPT (attempt 1..4)
    Consumer->>Svc: send(event, retryCount)
    alt Envio com sucesso
        Svc->>DB: Persiste status SUCCESS + providerId
        Svc-->>Consumer: Retorna normalmente
        Consumer-->>Binder: Sem exceção -> ACK
    else Erro transitório (tentativa < max-attempts) [Alvo Issue #5]
        Svc->>DB: Registra tentativa com falha (RETRYING)
        Svc-->>Consumer: Lança EmailSendException
        Consumer-->>Binder: Exceção -> Backoff exponencial (5s, 10s, 20s)
        Binder->>Consumer: Nova tentativa
    else Falha definitiva (esgotou max-attempts) [Alvo Issue #5]
        Svc->>DB: Registra falha final (FAILED)
        Svc-->>Consumer: Lança EmailSendException
        Binder->>DLQ: Republish para DLX/DLQ com headers x-exception-*
    end
```

> **Atenção (Estado Atual antes da Issue #5):** Atualmente `EmailService` e `ResendService` capturam a exceção no `catch` sem relançar, o que impede o acionamento do retry e da DLQ. A correção é escopo da **Issue #5**.

---

## 3. Seleção de Provedor de E-mail (`IEmailService`)

A seleção do provedor ocorre em tempo de bootstrap via `@ConditionalOnProperty(name = "mail.provider", havingValue = ...)`:

| `MAIL_PROVIDER` | Implementação | Mecanismo | Retorno de ID Externo |
| :--- | :--- | :--- | :--- |
| `resend` | `ResendService` | SDK oficial `com.resend:resend-java` | Sim (`data.getId()`, salvo em `resendId` para correlação de webhooks) |
| `smtp` | `EmailService` | `JavaMailSender` + `MimeMessageHelper` (UTF-8, HTML) | Não (`null`) |

---

## 4. Fluxo de Webhook do Resend (`POST /webhooks/resend`)

**Entry point:** `ResendWebhookController.handleWebhook()` -> `EmailLogService.updateStatus()`

```mermaid
sequenceDiagram
    participant Resend as Resend Webhook
    participant Ctrl as ResendWebhookController
    participant Svc as EmailLogService
    participant DB as PostgreSQL

    Resend->>Ctrl: POST /webhooks/resend (ResendWebhookEvent)
    Note over Ctrl: Issue #8: Validar assinatura Svix (svix-id, svix-timestamp, svix-signature)
    Ctrl->>Svc: updateStatus(event)
    Svc->>DB: Busca registro por resendId (event.data().email_id())
    alt Registro não encontrado
        Svc-->>Ctrl: false
        Note over Ctrl: Atual: 400 Bad Request (Issue #8 corrigirá para evitar retry loop)
    else Registro encontrado
        Svc->>Svc: Mapeia tipo do evento
        Note right of Svc: email.delivered -> DELIVERED<br/>email.bounced -> FAILED<br/>email.complained -> COMPLAINED
        Svc->>DB: Atualiza status e errorMessage (reason)
        Svc-->>Ctrl: true -> 200 OK
    end
```

---

## 5. Fluxo de Saúde e Métricas

| Endpoint | Origem | Finalidade |
| :--- | :--- | :--- |
| `GET /email/health` | `EmailController` | Health check simples / wake-up HTTP (`200 OK`). |
| `GET /actuator/health` | Spring Boot Actuator | Status detalhado da aplicação, banco e broker. |
| `GET /actuator/info` | Spring Boot Actuator | Metadados da aplicação. |
| `GET /actuator/prometheus` | Micrometer Prometheus | Scraping de métricas JVM, HTTP e Spring Cloud Stream. |
| `GET /swagger-ui.html` | Springdoc OpenAPI 3 | Documentação interativa da API HTTP. |

---

## 6. Fluxos Planejados (Issues #6 a #10)

- **Observabilidade (Issue #6):** Correlação ponta a ponta via MDC (`traceId`, `eventId`, `sourceService`, `provider`, `attempt`) com push estruturado ao Grafana Loki (`app=email-sender`, `env=prd|hml|dev`).
- **Auditoria 1:N & Idempotência (Issue #8):** Checagem de `UNIQUE(event_id)` antes do envio para evitar duplicação em reentregas do broker; separação entre `tb_email_messages` (estado atual + `html_body` condicional a `sensitive=false`) e `tb_email_events` (timeline imutável).
- **API Administrativa (Issue #9):** Endpoints `/api/emails` (paginação/filtros), `/api/emails/{id}` (detalhe + timeline), `/api/emails/{id}/resend` (reenvio controlado) e `/api/emails/metrics` (indicadores), protegidos por JWT/JWKS da `Auth.Api`.
- **Suppression List & Retenção LGPD (Issue #10):** Bloqueio automático de envios para destinatários com hard bounce/complaint e rotina agendada de expurgo de `html_body` vencidos.
