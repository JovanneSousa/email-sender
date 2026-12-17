## 📌 Resumo
<!-- Descreva de forma objetiva o que foi alterado, qual problema resolve e referencie a issue (ex.: Closes #5). -->

## 🎯 Tipo de Alteração
- [ ] `feat` (Nova funcionalidade)
- [ ] `fix` / `hotfix` (Correção de bug)
- [ ] `refactor` (Refatoração / desacoplamento)
- [ ] `docs` (Documentação / `CONTEXT.md` / `docs/`)
- [ ] `test` (Testes unitários, binder ou integração)
- [ ] `perf` (Otimização de queries, índices ou consumo)
- [ ] `chore` (Dependências Maven, `Dockerfile`, configs)
- [ ] `release` (Consolidação `preview` -> `main`)

## 🔄 Camadas e Fluxos Impactados
<!-- Ex: Consumer (EmailStreamConsumer), Providers (ResendService/EmailService), Webhook (ResendWebhookController), Persistence (Flyway/Repositories), Observability (Loki/MDC) -->
- 

## 🧪 Como foi testado
- [ ] Build e testes Maven (`.\mvnw.cmd clean test`) executados com sucesso
- [ ] Fluxo de mensageria validado (`spring-cloud-stream-test-binder` ou RabbitMQ local)
- [ ] Fluxo HTTP / Webhook validado (Swagger / Postman / curl) *(quando aplicável)*

## ⚠️ Impactos em Produtores, Broker e Deploy
<!-- Informe se houve mudança de contrato no EmailEvent que afete Auth.Api / Fin-API / SmartApi, mudança de topologia RabbitMQ, novas variáveis de ambiente ou migrations Flyway. -->
- [ ] Sem quebra de contrato RabbitMQ (`EmailEvent` / Exchange / Routing Key) — ou quebra documentada em `docs/contracts.md`
- [ ] Possui nova migration Flyway?
- [ ] Requer nova variável de ambiente / segredo (`LOKI_*`, `RABBIT_*`, `RESEND_*`, etc.)?

## ✅ Checklist
- [ ] Branch base correta e sincronizada (`preview` ou `main` conforme `docs/git-workflow.md`)
- [ ] Commits atômicos seguindo Conventional Commits
- [ ] `CONTEXT.md`, `docs/flows.md` e `docs/contracts.md` atualizados caso algum fluxo, contrato ou config tenha mudado
- [ ] Sem segredos, credenciais ou dados sensíveis hardcoded nos arquivos alterados
