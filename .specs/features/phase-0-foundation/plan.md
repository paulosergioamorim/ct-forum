# Phase 0 - Foundation

**Approved**: 2026-11-30 - user: "Sim, utilize as versões mais recentes possíveis do spring boot + kotlin"
**Settled mid-build:** versões: "utilize as versões mais recentes possíveis do spring boot + kotlin"; imagem do Postgres: "utilize a versão alpine da imagem do postgres"
**Review:** sent at 9850248 (base a4467c3)
**Fix pass:** done - framework 4xx now keep their status with stable codes (405 `method_not_allowed`, 406 `not_acceptable`, 415, 400 `validation_failed`) via ResponseEntityExceptionHandler; error bodies carry `title`, `detail` and `code` (`type` omitted = `about:blank` per RFC 9457); concurrency rule (AC 19) now has a deterministic test verified by mutation; AC 20 has a startup test verified by mutation; removed the Flyway-version test (framework behaviour, would break on V2); Scalar telemetry off. Not changed: users are not marked dev-only individually (realm displayName and the `Dev` last name only: the declarative profile rejects unknown attributes); CI stays unverified until a push

## Problem

O repositório não tem código: ninguém consegue subir uma API, fazer login no Keycloak, chamar uma rota protegida ou rodar um teste. Sem essa base, cada fatia da Fase 1 teria de decidir sozinha o formato de erro, a conversão de papéis do JWT, o esquema de `user_profile` e o contrato OpenAPI. A fonte da demanda é o `ROADMAP.md` (Fase 0) e as respostas Q1-Q25 em `.specs/features/roadmap/request.md` e na conversa; não há capturas.

Quando isto for entregue: o desenvolvedor roda `docker compose` e a API, abre `/docs`, faz login como `student`, `moderator` ou `admin` pelo Keycloak (PKCE), chama `GET /api/v1/me` e recebe o próprio perfil; o CI valida build, testes, lint e contrato.

## Shape

Reutiliza o que o Spring Boot já oferece (Resource Server, `ProblemDetail`, springdoc, Flyway, Testcontainers) em vez de código próprio; as regras que mudam resultado (conversão de papéis, geração do apelido, criação idempotente do perfil, formato de erro) ficam em classes puras ou serviços testados por `./gradlew test`, nunca só em configuração.

1. request com `Authorization: Bearer <jwt>` -> `SecurityFilterChain` (new) - valida assinatura, `iss` e expiração; `RealmRoleConverter` (new) transforma `realm_access.roles` em `ROLE_*`; sem token ou token inválido responde 401 em `ProblemDetail`
2. `MeController` (new) - `GET /api/v1/me` chama `ProfileService`
3. `ProfileService` (new) - `NicknameGenerator` (new) deriva o apelido de `preferred_username`; grava `user_profile` com `INSERT ... ON CONFLICT (sub) DO NOTHING` (door 1) e lê de volta
4. out: `200 {id, nickname, roles}`; erros de qualquer rota passam por `ApiExceptionHandler` (new) com `code` estável (door 3)

```mermaid
sequenceDiagram
    participant C as Client (Scalar/SPA)
    participant S as SecurityFilterChain
    participant R as RealmRoleConverter
    participant M as MeController
    participant P as ProfileService
    participant N as NicknameGenerator
    participant D as PostgreSQL
    participant E as ApiExceptionHandler
    C->>S: 1. GET /api/v1/me + Bearer JWT
    S->>R: 1. realm_access.roles -> ROLE_*
    S-->>E: 1. 401 se o token for inválido
    S->>M: 2. autenticado
    M->>P: 2. ensureProfile(sub, preferred_username)
    P->>N: 3. deriva o apelido
    P->>D: 3. INSERT ... ON CONFLICT DO NOTHING; SELECT
    P-->>M: perfil
    M-->>C: 4. 200 {id, nickname, roles}
    E-->>C: 4. erros em problem+json com code
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nada existe hoje; `sub` do JWT passa a ser a identidade do usuário na API (AD-006) |
| stored data | nada para migrar; a primeira migration cria `user_profile` |
| readers | `GET /api/v1/me` e a documentação em `/docs` leem o novo dado |

```mermaid
erDiagram
    USER_PROFILE
```

New: `user_profile` (sem relações ainda; posts e comentários da Fase 1 apontarão para `sub`). One-way constraints: `sub` é a chave primária e `lower(nickname)` é único (door 1).

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /health` | - | `{"status":"UP"}` | `200` | anyone |
| `GET /api/v1/me` | Bearer JWT | `{id, nickname, roles}` | `200`, `401 unauthenticated` | qualquer usuário autenticado; sem token recebe 401 |
| `GET /api/v1/admin/ping` | Bearer JWT | `{"pong":true}` | `200`, `401 unauthenticated`, `403 forbidden` | só `ADMIN`; sem token 401, outro papel 403 (rota de exemplo para provar o RBAC; removida quando a Fase 1 tiver uma rota admin real) |
| `GET /v3/api-docs` | - | OpenAPI 3 JSON | `200` | anyone (dev) |
| `GET /docs` | - | página Scalar | `200` | anyone (dev) |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. tabela `user_profile` | `sub uuid primary key`, `nickname varchar(30) not null`, `created_at timestamptz not null`, índice `unique (lower(nickname))`; migration `V1__user_profile.sql` | chave substituta UUID v7 + coluna `sub` única: exige um join e uma coluna a mais em toda tabela da Fase 1, sem ganho enquanto o Keycloak for o único IdP |
| 2. nomes no realm e no JWT | realm `forum`; papéis de realm `STUDENT`, `MODERATOR`, `ADMIN`; clients `forum-web` (público, PKCE `S256`) e `forum-api`; a API lê `realm_access.roles` | papéis por client (`resource_access`): amarra o papel ao client da SPA e quebra quando houver um segundo client |
| 3. contrato de erro | `application/problem+json` com `type`, `title`, `status`, `detail` e a propriedade `code` (`unauthenticated`, `forbidden`, `not_found`, `validation_failed`, `internal_error`; fix pass added `method_not_allowed`, `not_acceptable`, `unsupported_media_type`, `client_error`) | corpo de erro próprio sem RFC 9457: o front teria de tratar dois formatos |
| 4. prefixo de rota | negócio em `/api/v1/...`; `/health`, `/docs` e `/v3/api-docs` fora do prefixo | sem versão no caminho: quebra de contrato exigiria novo domínio |
| 5. dependências novas | Spring Boot (última 4.x estável), Kotlin, springdoc com módulo Scalar, Flyway, Testcontainers, ktlint (plugin Gradle) | detekt agora: análise estática extra sem demanda (Q25) |

- Nada mais nesta mudança é difícil de reverter

## Criteria

### S1: A API sobe e responde `/health` (P1)

Esqueleto do monorepo e API Spring Boot + Kotlin (Gradle KTS) em `packages/api`, rodando e testada.

**Acceptance Criteria**

1. WHEN qualquer cliente faz `GET /health` sem token THEN the system SHALL responder `200` com `{"status":"UP"}`
2. The build SHALL usar o `jvmToolchain` Java 27 se o Kotlin compilar e os testes passarem nele, senão Java 26, e registrar o resultado e a versão do Kotlin e do Spring Boot como `AD-007` em `.specs/STATE.md`
   - 27 compila e testa → toolchain 27; 27 falha na compilação do Kotlin → toolchain 26 e `AD-007` cita o erro
3. The system SHALL ficar em `packages/api` com group `br.edu.ctforum` e `rootProject.name = "forum-api"`, e `./gradlew build` na pasta SHALL sair com 0
4. IF uma rota não existe THEN the system SHALL responder `404` em `application/problem+json` com `code` `not_found`

### S2: Postgres, Keycloak e Mailpit sobem com um comando (P1)

`docker compose up` entrega o realm `forum` importado.

**Acceptance Criteria**

5. WHEN o desenvolvedor roda `docker compose -f packages/infra/docker-compose.yml up -d` THEN the system SHALL expor Postgres (5432), Keycloak (8180) e Mailpit (UI em 8025, SMTP 1025), e o realm `forum` SHALL ser importado de `packages/infra/keycloak/forum-realm.json`
6. WHEN um usuário se registra no realm com e-mail que não termina em `@uni.edu.br` THEN the Keycloak SHALL rejeitar o registro (validador `pattern` do perfil de usuário declarativo)
   - `ana@uni.edu.br` → aceito; `ana@gmail.com` → rejeitado; `ana@uni.edu.br.evil.com` → rejeitado
7. WHEN um usuário se registra THEN the Keycloak SHALL exigir verificação de e-mail e enviar a mensagem ao Mailpit, e o novo usuário SHALL receber o papel `STUDENT` por padrão
8. WHERE o realm é o de desenvolvimento the system SHALL incluir os usuários `student`, `moderator` e `admin` (e-mail `@uni.edu.br`, verificado, senha fixa documentada no arquivo, papéis `STUDENT`, `MODERATOR`, `ADMIN`), marcados como dev-only
9. The realm SHALL ter o client `forum-web` público com PKCE `S256` obrigatório e `redirectUris` para http://localhost:5173/* e http://localhost:8080/*, sem segredo, e o client dev-only `forum-e2e` com direct access grants apenas para o teste de integração

### S3: Resource Server valida o JWT e aplica o RBAC (P1)

Rota protegida de exemplo com 401/403 em `ProblemDetail`.

**Acceptance Criteria**

10. IF a requisição a `/api/v1/**` não traz token, ou traz token expirado, com assinatura inválida ou `iss` diferente de `KEYCLOAK_ISSUER_URI` THEN the system SHALL responder `401` com `code` `unauthenticated` e o cabeçalho `WWW-Authenticate: Bearer`
    - sem cabeçalho → 401; token expirado há 1s → 401; `iss` de outro realm → 401
11. WHEN um token válido tem `realm_access.roles` = `["ADMIN"]` THEN the system SHALL conceder `ROLE_ADMIN` e `GET /api/v1/admin/ping` SHALL responder `200 {"pong":true}`
12. IF um token válido não tem o papel `ADMIN` e chama `GET /api/v1/admin/ping` THEN the system SHALL responder `403` com `code` `forbidden`
    - só `STUDENT` → 403; `MODERATOR` → 403; sem claim `realm_access` → 403 (e não 500)
13. The system SHALL ler `KEYCLOAK_ISSUER_URI` do ambiente, com padrão http://localhost:8180/realms/forum, e NOT SHALL validar `aud` nesta fase
14. IF ocorre uma exceção não tratada THEN the system SHALL responder `500` com `code` `internal_error` e sem stack trace nem mensagem interna no corpo

### S4: Perfil criado no primeiro acesso (P1)

`GET /api/v1/me` com Flyway e Postgres real nos testes.

**Acceptance Criteria**

15. WHEN um usuário autenticado chama `GET /api/v1/me` pela primeira vez THEN the system SHALL criar o `user_profile` com `sub` do JWT e responder `200` com `{id, nickname, roles}`, onde `id` é o `sub` e `roles` são os papéis sem o prefixo `ROLE_`, em ordem alfabética
16. The `NicknameGenerator` SHALL derivar o apelido de `preferred_username` em minúsculas, trocando cada caractere fora de `[a-z0-9_]` por `_`, limitado a 30 caracteres
    - `Maria.Silva` → `maria_silva`; `joão` → `jo_o`; nome de 40 caracteres → primeiros 30; claim ausente → `user_` + 8 primeiros caracteres do `sub`
17. IF o apelido derivado já existe (sem diferenciar maiúsculas) para outro `sub` THEN the system SHALL acrescentar `_` e os 4 primeiros caracteres do `sub`, e o resultado SHALL continuar com no máximo 30 caracteres
    - `maria_silva` já usado → `maria_silva_3f9a`; nome de 30 caracteres já usado → corta para 25 e acrescenta o sufixo
18. WHEN o mesmo usuário chama `GET /api/v1/me` de novo THEN the system SHALL devolver o mesmo apelido e NOT SHALL criar outra linha
19. IF duas primeiras chamadas do mesmo `sub` chegam ao mesmo tempo THEN the system SHALL terminar com exatamente uma linha em `user_profile` e ambas responder `200` com o mesmo apelido (`INSERT ... ON CONFLICT (sub) DO NOTHING`)
20. WHEN a aplicação sobe THEN Flyway SHALL aplicar `V1__user_profile.sql` e a aplicação SHALL falhar na partida se o schema divergir (`ddl-auto=validate`)
21. WHEN o teste de integração roda THEN the system SHALL usar um Postgres de Testcontainers, sem depender do `docker compose`

### S5: Documentação OpenAPI com Scalar e checagem do contrato (P1)

`/docs` com "Try it" via OAuth2 PKCE.

**Acceptance Criteria**

22. WHEN qualquer cliente faz `GET /v3/api-docs` THEN the system SHALL responder `200` com OpenAPI 3 contendo `/health`, `/api/v1/me` e `/api/v1/admin/ping`, e o esquema de segurança `authorizationCode` do Keycloak com PKCE `S256` e client `forum-web`
23. WHEN um desenvolvedor abre `/docs` THEN the system SHALL mostrar a interface Scalar, e fazer login como `student` pelo Keycloak e chamar `GET /api/v1/me` SHALL devolver `200` (verificado no navegador)
24. The system SHALL manter o spec gerado em `packages/api/openapi.json`, e IF o spec gerado difere do arquivo commitado THEN `./gradlew test` SHALL falhar, e `./gradlew updateOpenApi` SHALL regenerar o arquivo
    - rota nova sem atualizar o arquivo → teste falha; após `updateOpenApi` → passa
25. The spec SHALL documentar as respostas de erro `401`, `403` e `500` com o esquema `ProblemDetail` incluindo `code`

### S6: CI e documentação do projeto (P1)

Pipeline e `CLAUDE.md` com comandos reais.

**Acceptance Criteria**

26. WHEN há push ou pull request THEN o workflow de CI em .github/workflows/ci.yml SHALL rodar `./gradlew build` (compilação, testes com Testcontainers, `ktlintCheck`, checagem do OpenAPI) com o mesmo JDK do toolchain, e falhar se qualquer etapa falhar
27. The `ktlintCheck` SHALL falhar quando um arquivo `.kt` viola o estilo, e `./gradlew ktlintFormat` SHALL corrigi-lo
28. WHEN um teste de integração sobe o Keycloak em container com o realm importado THEN the system SHALL obter um token do `student` pelo client `forum-e2e` e `GET /api/v1/me` SHALL responder `200` com `roles` contendo `STUDENT`; criar via API admin um usuário com e-mail `@gmail.com` SHALL falhar com `400`
29. The `CLAUDE.md` SHALL substituir a seção `Status` pelos diretórios reais (`packages/api`, `packages/infra`), pelos comandos de build, teste, lint e teste único, por como subir o Keycloak (realm `forum`, clients, arquivo do realm), pelas variáveis de ambiente (`KEYCLOAK_ISSUER_URI`, banco) e pelas senhas dev-only

## Out of scope

| Excluded | Why |
| --- | --- |
| `PATCH /me`, edição de apelido | Fase 1 (F1-S1) |
| Rate limit, notificações, LGPD | fora do MVP (decisão do usuário) |
| Validação de `aud` no JWT | Fase 4 (com o front e o deploy); só `iss` e assinatura agora |
| Deploy, imagem Docker da API, provedor | Fase 4 |
| Front React | Fase 4 |
| Federação com SSO da universidade, detekt | evolução futura (Q1, Q25) |
| Exposição de `/docs` em produção | decidir na Fase 4 (Q23) |
| Realm de produção | só o realm de desenvolvimento nesta fase |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Versão do Java | 27 se o Kotlin compilar e testar, senão 26 | regra do usuário: "a mais recente é a Java 27, e se não tiver compatibilidade com o Kotlin, utilize a 26"; a pesquisa só achou suporte do Kotlin 2.4.0 até Java 26 | y |
| Group e pacote | `br.edu.ctforum`, `forum-api` | Q19 aceita ("sim para todos") | y |
| Domínio de e-mail | `@uni.edu.br` (placeholder), validador `pattern` do perfil declarativo | Q20 aceita; troca depois é só editar o realm | y |
| E-mail em dev | Mailpit no compose | Q21 aceita | y |
| Usuários de teste | `student`, `moderator`, `admin`, dev-only | Q22 aceita | y |
| Rotas e docs | `/api/v1`, `/health`, `/docs`, `/v3/api-docs` públicos em dev | Q23 aceita | y |
| `user_profile` e apelido | derivado de `preferred_username`, sufixo com `sub`, índice único | Q24 aceita | y |
| Lint | ktlint | Q25 aceita | y |
| JDK, build, módulos | Gradle KTS, Spring MVC, Flyway, springdoc Scalar | Q9-Q16 aceitas | y |
| Onde nasce o perfil | só em `GET /api/v1/me`; rotas da Fase 1 reutilizam `ProfileService.ensureProfile` | evita consulta ao banco em toda requisição autenticada | n |
| `/health` | rota própria só de liveness, sem consultar o banco | simples; `actuator` fica para a Fase 4 | n |
| Pasta de infra | `packages/infra` (compose e realm) | conforma AD-001 (projetos sob `packages/`) | n |
| Porta da API | 8080; Keycloak em 8180 para não colidir | convenção local | n |
| Versão do Spring Boot e do módulo Scalar | última 4.x estável com springdoc 3.0.x (`springdoc-openapi-starter-webmvc-scalar`); confirmar compatibilidade no S1/S5 | a pesquisa achou o módulo em 3.0.3 e 2.8.17 | n |
| Verificação no navegador do `/docs` | feita no S5 com o Chrome automatizado; sem captura binding | não há captura | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source (não há fonte visual; a fonte é o `ROADMAP.md`).

## Sources

- `ROADMAP.md` - binding - escopo da Fase 0 (F0-S1 a F0-S6 e atualização do `CLAUDE.md`)
- `.specs/features/roadmap/request.md` - binding - respostas Q1-Q16 e decisões de stack
- conversa de 2026-11-30 - binding - respostas Q18-Q25 ("Sim para todos exceto a versão do java...")
- https://blog.jetbrains.com/kotlin/2026/06/kotlin-2-4-0-released/ - informational - Kotlin 2.4.0 anuncia suporte ao Java 26
- https://central.sonatype.com/artifact/org.springdoc/springdoc-openapi-starter-webmvc-scalar/ - informational - módulo Scalar do springdoc existe (3.0.3, 2.8.17)
