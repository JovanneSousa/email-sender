# CONTEXT.md — Email-Sender (Java 25 + Spring Boot 4)

> **Propósito:** Fonte única de verdade (AI-First) para agentes de IA e desenvolvedores entenderem rapidamente a arquitetura, padrões de código, topologia RabbitMQ, fluxos existentes, armadilhas conhecidas, decisões arquiteturais e regras de contribuição do **Email-Sender**.

---

## 1. Visão Geral do Projeto

Microsserviço/worker de disparo assíncrono e auditoria de e-mails em **Java 25** com **Spring Boot 4.0.2** e **Spring Cloud Stream (`2025.1.0`)**.

Atua como o **gateway único de envio de e-mails do ecossistema**, abstraindo o provedor de entrega (**Resend** ou **SMTP**), garantindo resiliência via mensageria (**RabbitMQ** com retry e DLQ), observabilidade técnica (**Grafana Loki** + **Prometheus/Actuator**) e persistência de histórico de negócio em **PostgreSQL** (base para a futura interface administrativa de acompanhamento, indicadores e reenvio).

### Integrações no Ecossistema
- **Sistemas Produtores (`Auth.Api`, `Fin-API`, `SmartApi`, etc.):** Publicam eventos de envio na Exchange compartilhada do RabbitMQ (`email.exchange`, tipo `topic`, routing key `email.send.<sistema>`). **Produtores nunca conhecem nem declaram a fila do `email-sender`.**
- **`RabbitMQ` (via Spring Cloud Stream Binder):** Transporte assíncrono com `processEmail-in-0`, retry exponencial e DLQ automática.
- **Provedores de E-mail:**
  - **Resend (`com.resend:resend-java:4.11.0`)** — provedor principal via API HTTP + webhooks de entrega (`POST /webhooks/resend`).
  - **SMTP (`spring-boot-starter-mail`)** — provedor alternativo via `JavaMailSender`.
  - Seleção controlada via propriedade `mail.provider` (`resend` ou `smtp`).
- **`PostgreSQL`:** Armazena o **histórico de negócio / auditoria** de e-mails enviados, status de entrega e eventos de webhook (separado dos logs técnicos da aplicação).
- **Observabilidade:** Métricas via **Actuator + Micrometer Prometheus** (`/actuator/prometheus`) e logs técnicos planejados para **Grafana Loki** (`loki4j`, labels `app=email-sender` e `env=prd|hml|dev`).

---

## 2. Estado das Branches (`main` vs `preview`)

> **Atenção antes de editar código:** Sempre confirme sua branch atual (`git branch --show-current`).
> - **`preview`:** Contém a migração para **Spring Cloud Stream** (`EmailStreamConsumer`, `spring-cloud-stream-binder-rabbit`, `pom.xml` limpo com `resend-java:4.11.0` e `spring-cloud-stream-test-binder`). É a branch base para o roadmap atual (Issues #4 a #10).
> - **`main`:** Ainda contém a implementação legada manual de Spring AMQP (`RabbitConfig`, `RabbitProperties`, `EmailConsumer`). Receberá `preview` via PR de release após as correções críticas da Issue #5.

---

## 3. Estrutura de Pacotes (`src/main/java/com/jovanne/email`)

| Pacote | Responsabilidade | Arquivos Atuais (`preview`) |
| :--- | :--- | :--- |
| `domain/entities` | Modelos de domínio e entidades JPA | `EmailEvent` (record), `EmailSendLog` (`tb_email_log`) |
| `domain/enums` | Enums de domínio | `EmailStatus` (`SUCCESS`, `DELIVERED`, `FAILED`, `COMPLAINED`, `RETRYING`), `EmailType` *(será removido na Issue #7)* |
| `domain/exceptions` | Exceções de domínio | `EmailSendException` |
| `domain/interfaces` | Portas/contratos de domínio | `IEmailService`, `IEmailLogRepository` |
| `application/services` | Orquestração, provedores e persistência de auditoria | `ResendService` (`mail.provider=resend`), `EmailService` (`mail.provider=smtp`), `EmailLogService`, `EmailTemplateService` *(será removido na Issue #7)* |
| `application/dtos` | DTOs de integração e webhooks | `ResendWebhookEvent`, `Dados`, `ResendEmailRequestDTO` |
| `infraestructure/consumer/config` | Binding funcional Spring Cloud Stream | `EmailStreamConsumer` (`@Bean Consumer<Message<EmailEvent>> processEmail()`) |
| `infraestructure/data/repositories` | Adaptadores JPA / PostgreSQL | `IEmailSendLogRepository`, `JpaEmailLogRepository` |
| `infraestructure/http/controllers` | Endpoints HTTP internos/admin | `EmailController` (`GET /email/health`) |
| `infraestructure/http/webhooks` | Recepção de webhooks de provedores | `ResendWebhookController` (`POST /webhooks/resend`) |

> **Nota:** O pacote `infraestructure` possui um typo histórico (`infraestructure` em vez de `infrastructure`). Não renomear fora de uma issue dedicada para evitar diffs ruidosos.

---

## 4. Diretrizes e Decisões Arquiteturais (Roadmap Aprovado)

Ao implementar novas features ou refactors, siga rigorosamente as decisões consolidadas nas issues [#4](https://github.com/JovanneSousa/email-sender/issues/4) a [#10](https://github.com/JovanneSousa/email-sender/issues/10):

1. **Separação Logs Técnicos vs. Logs de Negócio:**
   - **Grafana Loki (Issue #6):** Logs técnicos/observabilidade da aplicação (`loki4j-logback-appender`, `LOKI_URL`, `LOKI_USERNAME`, `LOKI_PASSWORD`, `LOKI_ENV`, labels `app=email-sender` e `env=prd|hml|dev`, fail-fast fora de `dev`, correlação MDC com `traceId`, `eventId`, `sourceService`, `provider`, `attempt`). Nunca logar `htmlBody`, senhas ou tokens.
   - **PostgreSQL (Issue #8):** Ledger de negócio para a futura interface administrativa (`tb_email_messages` + `tb_email_events` em relação 1:N), gerenciado com **Flyway** (`ddl-auto: validate`) e timestamps em **UTC** (`Instant` / `timestamptz`).
2. **Responsabilidade de Topologia RabbitMQ (Issue #5):**
   - **Exchange (`topic`, ex.: `email.exchange`):** Contrato compartilhado entre produtores e consumidor.
   - **Queue, Binding (`email.send.#`) e DLX/DLQ:** 100% responsabilidade do `email-sender`.
   - **Exceções e Retry:** Falhas transitórias de envio **devem** relançar `EmailSendException` para que o Spring Cloud Stream execute `max-attempts: 4`, backoff exponencial e `republish-to-dlq: true`.
3. **Pure Relay / Desacoplamento de Templates (Issue #7):**
   - O `email-sender` **não** deve conhecer tipos de negócio (`EmailType`) nem manter templates hardcoded por sistema consumidor.
   - Produtores enviam `htmlBody` (e `textBody` opcional) pronto, junto com `sourceService` e `sensitive`.
4. **Proteção LGPD para Reenvio na UI (Issues #8 e #9):**
   - Persistir `html_body` apenas quando `sensitive=false`.
   - E-mails sensíveis (reset de senha, OTP, links mágicos) devem vir com `sensitive=true`, salvando `html_body = null` e bloqueando visualização do corpo e reenvio manual pela API/UI.
5. **Idempotência e Segurança:**
   - Idempotência obrigatória via `UNIQUE(event_id)` em `tb_email_messages`.
   - Webhook do Resend deve validar assinatura Svix.
   - Futura API administrativa (`GET /api/emails`, `POST /api/emails/{id}/resend`, `GET /api/emails/metrics`) deve exigir JWT/JWKS da `Auth.Api` com claims granulares (`EMAIL:LOG_LER`, `EMAIL:REENVIAR`, `EMAIL:SUPPRESSION_GERENCIAR`).

---

## 5. Arquivos Essenciais para Leitura (Antes de Alterar Código)

1. **Configuração & Build:**
   - `pom.xml` — Java 25, Spring Boot 4.0.2, Spring Cloud 2025.1.0, Resend SDK 4.11.0.
   - `src/main/resources/application.yml` — Bindings Spring Cloud Stream, RabbitMQ, PostgreSQL, Actuator e Provedores.
   - `Dockerfile` — Build multi-stage Maven + Temurin 25 Alpine.
2. **Mensageria & Provedores:**
   - `src/main/java/com/jovanne/email/infraestructure/consumer/config/EmailStreamConsumer.java`
   - `src/main/java/com/jovanne/email/application/services/ResendService.java`
   - `src/main/java/com/jovanne/email/application/services/EmailService.java`
3. **Auditoria & Webhooks:**
   - `src/main/java/com/jovanne/email/application/services/EmailLogService.java`
   - `src/main/java/com/jovanne/email/infraestructure/http/webhooks/ResendWebhookController.java`
4. **Documentação Complementar:**
   - **[docs/flows.md](docs/flows.md)** — Diagramas Mermaid e detalhamento de fluxos.
   - **[docs/contracts.md](docs/contracts.md)** — Contrato RabbitMQ (topologia + schema JSON para produtores).
   - **[docs/git-workflow.md](docs/git-workflow.md)** — Branches, commits atômicos e PRs.

---

## 6. Pontos de Atenção e Armadilhas Conhecidas (Estado Atual em `preview`)

> Os itens abaixo estão mapeados nas issues abertas e devem ser considerados antes de qualquer deploy:

- **[CRÍTICO — Issue #5] Exceções engolidas em `EmailService` e `ResendService`:** O `catch` atual não relança `EmailSendException`, fazendo o Spring Cloud Stream enviar `ACK` mesmo em erro (retry e DLQ inativos até o fix da #5).
- **[ALTO — Issue #7] Templates inexistentes em `EmailTemplateService`:** Apenas `EmailTemplate.html` existe em `src/main/resources/templates/`, mas o `switch` referencia `GenericTemplate.html` e `WelcomeTemplate.html` (erro em runtime). Além disso, `EmailTemplate.html` possui texto hardcoded de `AuthSystem`.
- **[ALTO — Issue #8] Sem idempotência e sem validação de webhook:** Reentregas RabbitMQ podem duplicar envios e `POST /webhooks/resend` não valida assinatura Svix.
- **[MÉDIO — Issue #8] `ddl-auto: update`, `show-sql: true` e fuso `GMT-4`:** Substituir por Flyway (`validate`), desligar `show-sql` fora de `dev` e padronizar UTC.
- **[BAIXO — Issue #5] Porta no `Dockerfile`:** `Dockerfile` declara `EXPOSE 8080`, mas `application.yml` usa `server.port: 8083`.

---

## 7. Variáveis de Ambiente Obrigatórias

| Categoria | Variáveis |
| :--- | :--- |
| **Banco (PostgreSQL)** | `DB_URL`, `DB_USER`, `DB_PASS` |
| **RabbitMQ / Stream** | `RABBIT_HOST`, `RABBIT_PORT`, `RABBIT_USER`, `RABBIT_PASS`, `RABBIT_VH` (default `/`), `EMAIL_EXCHANGE`, `EMAIL_QUEUE`, `EMAIL_ROUTING_KEY`, `EMAIL_DLX`, `EMAIL_DLQ`, `EMAIL_DLQ_ROUTING_KEY` |
| **Provedor de E-mail** | `MAIL_PROVIDER` (`resend` ou `smtp`), `DOMAIN_USER`, `API_KEY` (Resend), `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD` (SMTP) |
| **Observabilidade (Issue #6)** | `LOKI_URL`, `LOKI_USERNAME`, `LOKI_PASSWORD`, `LOKI_ENV` |

---

## 8. Comandos Úteis

```powershell
# Compilar e executar testes unitários / binder
.\mvnw.cmd clean test

# Empacotar JAR sem rodar testes
.\mvnw.cmd clean package -DskipTests

# Executar a aplicação localmente (porta padrão 8083; Swagger em /swagger-ui.html)
.\mvnw.cmd spring-boot:run

# Build da imagem Docker
docker build -t email-sender .
```

---

## 9. Fluxo Git, Branches, Commits e PRs

Este repositório segue a padronização de branches intermediárias (`preview` -> `main`), Conventional Commits e commits atômicos espelhada na `fin-api`. Consulte **[docs/git-workflow.md](docs/git-workflow.md)** e **[.github/pull_request_template.md](.github/pull_request_template.md)**.
