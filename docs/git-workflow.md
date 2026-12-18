# Estratégia Git: Branches, Commits e Pull Requests — Email-Sender (`docs/git-workflow.md`)

Este documento define o fluxo de versionamento do **Email-Sender**, espelhando o padrão da `fin-api` e otimizado para colaboração humana e **fluxo AI-First** (commits semânticos, commits atômicos, rastreabilidade de contratos de mensageria e Pull Requests padronizados).

---

## 1. Estratégia de Branches

O repositório utiliza uma **branch intermediária (`preview`)** para isolar e homologar alterações antes da promoção para `main`:

```mermaid
flowchart LR
    F["Branches de Trabalho (feat/*, fix/*, refactor/*, test/*, chore/*)"] -->|PR #1: Homologação| P["preview (Integração & Homologação)"]
    P -->|PR #2: Release| M["main (Estável / Produção)"]
    H["hotfix/* ou docs/* (Exceções)"] -->|PR direto| M
    M -.->|Sync obrigatório pós-merge| P
```

### Estrutura e Regras
1. **`main` (Produção / Estável):**
   - Contém o código consolidado, testado e estável.
   - **Nunca** realizar commits diretos de funcionalidades na `main`.
   - Recebe merges via Pull Request a partir da `preview` ou de branches de exceção (`hotfix/*`, `docs/*`).
2. **`preview` (Branch Intermediária de Homologação):**
   - Concentra entregas parciais para validação integrada com os produtores (`Auth.Api`, `Fin-API`, `SmartApi`), RabbitMQ, PostgreSQL, Grafana Loki e provedores de e-mail (Resend / SMTP).
   - **Importante:** Sempre manter sincronizada com a `main` após releases ou hotfixes para evitar divergência de arquitetura/contratos entre branches.
3. **Branches de Trabalho (`<tipo>/<descricao-kebab-case>`):**
   - Devem ser curtas, focadas em um único escopo/issue e criadas a partir da branch base atualizada:
     - `feat/` — Nova funcionalidade, endpoint ou integração (ex.: `feat/observabilidade-grafana-loki`)
     - `fix/` — Correção de bug (ex.: `fix/spring-cloud-stream-retry-dlq`)
     - `refactor/` — Melhoria interna de arquitetura/código sem mudar escopo funcional ou refatoração de contrato planejada (ex.: `refactor/desacoplamento-contrato-e-templates`)
     - `test/` — Criação ou ampliação de testes unitários/integração (ex.: `test/spring-cloud-stream-dlq`)
     - `docs/` — Documentação técnica e guia AI-First (ex.: `docs/gitflow-e-documentacao-ai-first`)
     - `chore/` — Atualização de dependências Maven, `Dockerfile`, configs (ex.: `chore/atualizar-spring-cloud`)
     - `hotfix/` — Correção crítica urgente em produção

### Ciclo de Vida Recomendado
1. Atualizar a branch base:
   ```powershell
   git checkout preview
   git pull origin preview
   ```
2. Criar a branch de trabalho:
   ```powershell
   git checkout -b feat/nome-da-entrega
   ```
3. Desenvolver, validar build e rodar os testes:
   ```powershell
   .\mvnw.cmd clean test
   ```
4. Abrir **PR da branch de trabalho -> `preview`**, referenciando a issue (`Refs #N` ou `Closes #N`).
5. Após validação integrada em homologação, abrir **PR de consolidação (`preview` -> `main`)**.
6. Sincronizar `main` com `preview` e remover a branch de trabalho mergeada.

---

## 2. Convenção de Mensagens de Commit e Commits Atômicos

Adotamos **Conventional Commits** em português, no modo imperativo, sem ponto final no título, combinados com a prática obrigatória de **commits atômicos**:

### Regra de Commits Atômicos
- **Uma responsabilidade coesa por commit:** cada commit deve representar uma única mudança lógica completa (ex.: separar uma migration Flyway, um refactor de serviço, um teste e uma atualização de documentação em commits distintos quando não forem estritamente acoplados).
- **Estado sempre compilável e testável:** nenhum commit intermediário deve deixar o projeto quebrando build (`.\mvnw.cmd test-compile`) ou testes (`.\mvnw.cmd test`).
- **Facilidade de revisão e reversão:** commits pequenos e focados simplificam code review (humano e por agentes de IA), tornam `git bisect` confiável e permitem `git revert` isolado.

```text
<tipo>(<escopo>): <descrição curta e objetiva>

[corpo opcional: explica o PORQUÊ da alteração, impactos no contrato RabbitMQ ou migrations]

[rodapé opcional: BREAKING CHANGE, Refs #issue]
```

> **Evolução do padrão:** O histórico anterior utilizava prefixos com barra (`fix/ ...`, `refactor/ ...`). Padronizar novas entregas com `<tipo>(<escopo>): <descrição>` mantém o histórico limpo e otimizado para agentes de IA e automações de release.

### Tipos Permitidos
| Tipo | Uso |
| :--- | :--- |
| `feat` | Novo recurso, endpoint administrativo, integração Loki ou regra de negócio |
| `fix` | Correção de bug em consumer, retry/DLQ, provedor de e-mail ou webhook |
| `hotfix` | Correção urgente diretamente para produção |
| `refactor` | Reestruturação interna, desacoplamento ou evolução de arquitetura |
| `test` | Adição ou manutenção de testes unitários, binder ou Testcontainers |
| `docs` | Atualização de `CONTEXT.md`, `README.md` ou `docs/*` |
| `perf` | Otimização de queries JPA/PostgreSQL, índices ou concorrência de consumo |
| `chore` | Dependências Maven (`pom.xml`), `Dockerfile`, configurações de build |

### Escopos Sugeridos
`messaging`, `domain`, `providers`, `webhook`, `persistence`, `migrations`, `observability`, `api`, `security`, `tests`, `docker`, `docs`, `deps`

### Exemplos
```text
docs(gitflow): cria guia de branches, template de PR e documentação AI-First
fix(messaging): relança EmailSendException para acionar retry e DLQ no Spring Cloud Stream
feat(observability): integra Logback com Grafana Loki e correlação MDC
refactor(domain): remove templates Thymeleaf e adota contrato Pure Relay no EmailEvent
refactor(persistence): adiciona Flyway e separa tb_email_messages de tb_email_events
feat(api): expõe listagem paginada e reenvio manual protegidos por JWKS
```

---

## 3. Padrão de Pull Requests (PR)

- **Título da PR de Trabalho:** Segue o formato do commit principal (ex.: `fix(messaging): corrige retry e DLQ no Spring Cloud Stream`).
- **Título da PR de Release (`preview` -> `main`):** `release: consolida entregas para main (<resumo>)`.
- **Descrição:** Utilize sempre o template oficial em [`.github/pull_request_template.md`](../.github/pull_request_template.md), destacando impactos em contratos RabbitMQ consumidos pelos produtores (`Auth.Api`, `Fin-API`, `SmartApi`), novas variáveis de ambiente ou migrations Flyway.
