# 📧 Email-Sender — Serviço Assíncrono de Envio e Auditoria de E-mails

O **Email-Sender** é um microsserviço desenvolvido em **Java 25** com **Spring Boot 4** e **Spring Cloud Stream**, responsável pelo processamento assíncrono, disparo resiliente e auditoria de e-mails para todo o ecossistema (`Auth.Api`, `Fin-API`, `SmartApi` e futuros serviços).

---

## 📚 Documentação AI-First & Arquitetura

| Documento | Conteúdo |
| :--- | :--- |
| **[CONTEXT.md](CONTEXT.md)** | Fonte única de verdade: arquitetura, padrões, variáveis de ambiente, armadilhas conhecidas e estado das branches. |
| **[docs/flows.md](docs/flows.md)** | Diagramas Mermaid dos fluxos de mensageria, retry/DLQ, provedores e webhooks. |
| **[docs/contracts.md](docs/contracts.md)** | Topologia RabbitMQ (dono de Exchange vs Queue/DLQ) e schema JSON do `EmailEvent` para produtores. |
| **[docs/git-workflow.md](docs/git-workflow.md)** | Estratégia de branches (`preview` -> `main`), Conventional Commits, commits atômicos e padrão de PRs. |

---

## 🏗️ Papel no Ecossistema

1. **Gateway Agnóstico de Provedores:** Abstrai o disparo entre **Resend** (API + Webhooks) e **SMTP** (`JavaMailSender`), selecionado via `MAIL_PROVIDER`.
2. **Mensageria Resiliente (Spring Cloud Stream + RabbitMQ):** Consome eventos da exchange compartilhada (`email.exchange`, tipo `topic`, binding `email.send.#`), gerenciando sua própria fila durável, política de retry exponencial (`max-attempts: 4`) e Dead Letter Queue (`republish-to-dlq: true`).
3. **Auditoria de Negócio (PostgreSQL):** Persiste o histórico de envios e atualizações de entrega via webhooks (base para a futura interface administrativa de acompanhamento, indicadores e reenvio).
4. **Observabilidade Técnica:** Métricas via **Actuator + Prometheus** (`/actuator/prometheus`) e logs estruturados planejados para **Grafana Loki** (`app=email-sender`, `env=prd|hml|dev`).

---

## 🚀 Stack Tecnológica

- **Linguagem & Runtime:** Java 25
- **Framework:** Spring Boot 4.0.2
- **Mensageria:** Spring Cloud Stream (`2025.1.0`) — RabbitMQ Binder
- **Persistência:** PostgreSQL + Spring Data JPA
- **Provedores de E-mail:** Resend Java SDK (`4.11.0`) & Spring Mail (SMTP)
- **Observabilidade & Docs:** Spring Boot Actuator, Micrometer Prometheus, Springdoc OpenAPI 3 (`/swagger-ui.html`)

---

## ⚙️ Variáveis de Ambiente Principais

```properties
# Banco de Dados (PostgreSQL)
DB_URL=jdbc:postgresql://localhost:5432/email_db
DB_USER=postgres
DB_PASS=postgres

# RabbitMQ & Spring Cloud Stream
RABBIT_HOST=localhost
RABBIT_PORT=5672
RABBIT_USER=guest
RABBIT_PASS=guest
RABBIT_VH=/
EMAIL_EXCHANGE=email.exchange
EMAIL_QUEUE=email-service.queue
EMAIL_ROUTING_KEY=email.send.#
EMAIL_DLX=email.dlx
EMAIL_DLQ=email-service.dlq
EMAIL_DLQ_ROUTING_KEY=email.dlq

# Provedor de E-mail ("resend" ou "smtp")
MAIL_PROVIDER=resend
DOMAIN_USER=noreply@seudominio.com
API_KEY=re_xxxxxxxxx

# SMTP (quando MAIL_PROVIDER=smtp)
MAIL_HOST=smtp.exemplo.com
MAIL_PORT=587
MAIL_USERNAME=usuario
MAIL_PASSWORD=senha
```

---

## 🛠️ Como Executar

### Pré-requisitos
- Java 25 SDK
- Instância de PostgreSQL e RabbitMQ

### Comandos

```powershell
# Compilar e rodar testes
.\mvnw.cmd clean test

# Executar a aplicação (porta padrão 8083)
.\mvnw.cmd spring-boot:run

# Build Docker
docker build -t email-sender .
```

### Endpoints Principais
- **Health (App):** `GET http://localhost:8083/email/health`
- **Health (Actuator):** `GET http://localhost:8083/actuator/health`
- **Métricas Prometheus:** `GET http://localhost:8083/actuator/prometheus`
- **Swagger UI:** `http://localhost:8083/swagger-ui.html`
- **Webhook Resend:** `POST http://localhost:8083/webhooks/resend`

---

## 🤝 Contribuição

Siga o fluxo de branches (`preview` -> `main`), commits atômicos e o template de Pull Request documentados em **[docs/git-workflow.md](docs/git-workflow.md)**.

---

## 📝 Licença

Desenvolvido por **Jovane Sousa**.
