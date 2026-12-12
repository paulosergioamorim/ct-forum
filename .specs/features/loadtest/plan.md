# Loadtest

**Approved**: 2026-12-12 - user: "aprovado, pode começar pelo S1, faça commits pequenos e código enxuto, sem cerimônia"
**Settled mid-build:** 2026-12-12, commits pequenos e código enxuto - user: "faça commits pequenos e código enxuto, sem cerimônia"; 2026-12-12, voters are different users - user: "Teria como criar mais usuários para testar votos de usuários diferentes"; token cache per user and a Keycloak-only simulation - user: "sim. seria possível também criar um teste apenas para exercitar o kc?"; the Keycloak simulation also reads the issuer's configuration and keys - user: "No keycloak simulation também inclua a validação de token (issuer uri), visto que é uma rota que a api frequentemente também chama"
**Review:** pending
**Fix pass:** pending

## Problem

Ninguém sabe quanto tráfego a API aguenta. Hoje os testes provam que cada rota está certa (Testcontainers, um usuário por vez), mas nada mede o que acontece com dezenas de usuários simultâneos: o feed por `new`/`top`/`hot`, a busca, a contagem de notificações, votos concorrentes e o upload de anexos. Uma consulta lenta ou um pool de conexões pequeno só aparece em produção, para quem já está usando. O pedido não traz medições nem metas; não há evidência de gargalo, só a ausência de qualquer medida.

Quando isto for entregue, quem mantém o projeto roda um comando contra o stack local e recebe um relatório com taxa de erro, throughput e latência (p95/p99) por rota, e uma regressão grande de erro faz o comando falhar.

## Shape

Reusa o stack do compose (`packages/infra`, perfil `full`), o client dev `forum-e2e` (password grant) e os usuários `student`, `moderator` e `admin`; não toca em código de produção. O loadtest não tem regra de negócio: o que ele afirma (status 2xx, taxa de erro) roda no próprio Gatling, e o teste dele é rodar a Smoke contra o stack.

1. `loadtest` (new) - lê `LOADTEST_*` do ambiente e pede um token por usuário ao Keycloak (exists), uma vez por usuário virtual
2. `loadtest` (new) - cria os usuários votantes no Keycloak (exists) pela Admin API e semeia categorias, posts e comentários pela API (exists) como `moderator`/`student`
3. `loadtest` (new) - executa os cenários de leitura, escrita, anexos e moderação contra a API (exists), direto, sem o Caddy
4. out: relatório HTML em `build/reports/gatling/` e código de saída diferente de zero quando uma assertion falha

```mermaid
sequenceDiagram
    participant L as loadtest
    participant K as Keycloak
    participant A as API
    L->>K: 1. password grant (forum-e2e)
    K-->>L: access token
    L->>A: 2. seed (categorias, posts, comentários)
    L->>A: 3. cenários com Bearer token
    A-->>L: respostas
    L-->>L: 4. relatório e assertions
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nenhum termo muda |
| stored data | a seed grava categorias, posts e comentários no Postgres do stack local; nada a migrar. Os dados ficam no banco até `down -v` |
| readers | nenhum |

```mermaid
erDiagram
    Category ||--o{ Post : contains
    Post ||--o{ Comment : has
```

New: nothing - os dados são os de `content`, criados pela API. One-way constraints: none.

## Surface

None - nothing consumed outside. O loadtest só chama rotas existentes de `/api/v1`.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| Projeto Gradle próprio | `packages/loadtest/` com `settings.gradle.kts`, wrapper próprio, plugin `io.gatling.gradle`, Kotlin, fontes em `src/gatling/kotlin/br/edu/ctforum/loadtest/`, toolchain Java 26 (AD-007) | subprojeto do build de `packages/api`: o Gatling e suas dependências entrariam no `./gradlew build` da API e no pin do `kotlin-compiler-embeddable` do ktlint |
| Configuração por ambiente | `LOADTEST_BASE_URL` (padrão `http://localhost:8080`), `LOADTEST_KEYCLOAK_URL` (padrão `http://localhost:8180`), `LOADTEST_USERS` (padrão `student,moderator,admin`, senha = nome) | arquivo de propriedades no repo: valores por ambiente não devem ir para o git |
| Limites do rate limit sobrescritos por um compose próprio | `packages/loadtest/docker-compose.yml` que só adiciona o `environment` da API; sobe com `-f packages/infra/docker-compose.yml -f packages/loadtest/docker-compose.yml --profile full up -d` | editar o compose do infra: afrouxaria o stack de dev; flag no código da API: mudaria produção para servir a um teste |

- Nothing else in this change is hard to reverse

## Criteria

### S1: A Smoke autenticada roda contra o stack (P1)

Um usuário virtual obtém token, chama a API e o comando termina com sucesso; é o esqueleto que os outros slices ampliam.

**Acceptance Criteria**

1. WHEN `./gradlew gatlingRun --simulation br.edu.ctforum.loadtest.simulations.SmokeSimulation` roda em `packages/loadtest` com o stack `full` no ar THEN the system SHALL obter um token de `forum-e2e` para `student` e chamar `GET /api/v1/me` com 200, e o comando SHALL sair com código 0
2. IF o Keycloak recusa as credenciais (401) THEN the system SHALL falhar a simulação com a mensagem do status, sem chamar a API
3. IF qualquer requisição da Smoke não responde 2xx THEN the system SHALL sair com código diferente de zero
   - `GET /api/v1/me` 200 → sai 0; a API fora do ar → sai ≠ 0
4. WHEN o stack sobe com o compose do loadtest THEN the API SHALL aceitar mais requisições por usuário que o padrão de `forum.rate-limit` (sobrescrito por ambiente)
   - 200 `GET /api/v1/posts` em 1 s com o mesmo token → nenhum 429
5. The loadtest SHALL ter `packages/loadtest/CLAUDE.md` com os comandos de subir o stack, rodar cada simulação e abrir o relatório, e o `CLAUDE.md` da raiz SHALL listá-lo em `## Packages`

### S2: Seed e carga de leitura (P1)

Com dados semeados, a Load de leitura exercita o feed, o post, os comentários, a busca e as notificações e falha se muita coisa dá erro.

**Acceptance Criteria**

6. WHEN uma simulação que precisa de dados começa THEN the system SHALL criar, antes da carga, ao menos 3 categorias, 200 posts e 5 comentários por post pela API, e a carga SHALL ler esses ids
7. WHEN o seed roda duas vezes no mesmo banco THEN the system SHALL seguir sem erro, criando dados novos (nomes de categoria únicos por execução)
8. WHEN a `LoadSimulation` roda THEN the system SHALL percorrer `GET /api/v1/posts` com `sort=new`, `top` e `hot`, a página seguinte pelo cursor, `GET /api/v1/posts/{id}`, `GET /api/v1/posts/{postId}/comments`, `GET /api/v1/posts/search`, `GET /api/v1/categories` e `GET /api/v1/notifications/unread-count`, com 2xx
9. IF mais de 1% das requisições da `LoadSimulation` falham THEN the system SHALL sair com código diferente de zero
   - 0 de 1000 falham → sai 0; 11 de 1000 falham → sai ≠ 0
10. The system SHALL escrever o relatório HTML em `packages/loadtest/build/reports/gatling/` e `build/` SHALL estar fora do git
11. The loadtest SHALL aceitar `LOADTEST_USERS_PER_SECOND` e `LOADTEST_DURATION_SECONDS` para ajustar a carga sem editar código, com padrões documentados no `CLAUDE.md`

### S3: Escrita: post, comentário e voto (P2)

A carga inclui o que muda dados e o que disputa a mesma linha.

**Acceptance Criteria**

12. WHEN um usuário virtual escreve THEN the system SHALL criar post (`POST /api/v1/categories/{categoryId}/posts`) e comentar (`POST /api/v1/posts/{postId}/comments`) com 2xx
13. WHEN vários usuários votam no mesmo post ao mesmo tempo (`PUT /api/v1/posts/{id}/vote`) THEN the system SHALL terminar sem 5xx
   - 50 estudantes distintos (`voter-1` a `voter-50`, criados pelo seed na Admin API do Keycloak) votam +1 no mesmo post → nenhum 5xx; `DELETE` do voto em seguida → 2xx
14. IF uma resposta é 429 `rate_limited` THEN the system SHALL contá-la como falha da simulação (os limites estão sobrescritos, então 429 indica ambiente errado)

### S4: Anexos e moderação (P2)

Os fluxos de upload e de fila de denúncias entram na mesma carga.

**Acceptance Criteria**

15. WHEN um usuário virtual anexa um arquivo THEN the system SHALL pedir `POST /api/v1/attachments`, enviar o corpo à URL assinada do RustFS, confirmar com `POST /api/v1/attachments/{id}/confirm` e criar um post com o anexo, tudo com 2xx
16. WHEN `student` denuncia um post (`POST /api/v1/posts/{id}/reports`) e `moderator` lê `GET /api/v1/moderation/reports` e resolve (`POST /api/v1/moderation/reports/{id}/resolution`) THEN the system SHALL terminar com 2xx
17. IF o RustFS não responde ao envio assinado THEN the system SHALL contar a falha na simulação, não pular o passo

### S5: Stress (P3)

Uma rampa até degradar, para achar o limite.

**Acceptance Criteria**

18. WHEN a `StressSimulation` roda THEN the system SHALL subir a taxa de chegada em degraus (`LOADTEST_STRESS_STEPS`, padrão 5 degraus de 1 min, dobrando a taxa a cada degrau) sobre os cenários de leitura e escrita
19. The `StressSimulation` SHALL terminar com código 0 mesmo com erros (o objetivo é achar o limite, não passar) e o relatório SHALL mostrar a taxa de erro por degrau

### S6: Keycloak sozinho (P3)

Um teste só do login, para medir o Keycloak sem a API no caminho.

**Acceptance Criteria**

20. WHEN a `KeycloakSimulation` roda THEN the system SHALL pedir `LOADTEST_KEYCLOAK_LOGINS_PER_SECOND` tokens por segundo (padrão 20) durante `LOADTEST_DURATION_SECONDS`, sem usar o cache de tokens e sem chamar a API, e SHALL ler também `/.well-known/openid-configuration` e `/protocol/openid-connect/certs` do realm, com 200, a cada token (o que a API lê para validar um token)
21. IF mais de 1% dos logins falham THEN the system SHALL sair com código diferente de zero
   - 0 de 1000 falham → sai 0; Keycloak fora do ar → sai ≠ 0

## Out of scope

| Excluded | Why |
| --- | --- |
| Meta de p95/p99 como critério de aceite | é meta de serviço, não se resolve em uma execução; a primeira rodada define a linha de base e o relatório mostra os percentis |
| Rodar no CI | o usuário escolheu execução local e manual |
| Medir o rate limit | o usuário escolheu limites altos; o limitador já tem teste (`RateLimitedIntegrationTest`) |
| Rodar em produção | `forum-e2e` não existe no realm de produção (AD-065) |
| Lint do projeto de loadtest | sem decisão do usuário; não se adiciona ktlint nem Spotless sem pedido |
| Muitos usuários distintos nos cenários de leitura e escrita | só os votantes (critério 13) são usuários distintos, criados pela Admin API do Keycloak no seed; leitura e escrita seguem com os usuários de dev |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Alvo da carga | stack `--profile full`, API direto em `http://localhost:8080` (porta publicada pelo override do loadtest) | o teste mede a API, sem o proxy; o upload continua na URL assinada que a API devolve | y |
| Quem escreve | `student` escreve, `moderator` cria categorias e modera | as regras de papel e o rate limit das escritas valem para estudante | n |
| Versão do Gatling | a última estável compatível com o Gradle 9.x do projeto | o projeto usa as versões mais recentes possíveis (AD-007) | n |
| Tamanho do seed | 3 categorias, 200 posts, 5 comentários por post | grande o bastante para paginar o feed, pequeno para semear em segundos | n |
| Escopo da primeira versão | leitura, escrita, anexos e moderação | user: escolheu as quatro opções | y |
| Rate limit | API sobe com limites altos por um compose próprio | user: "Subir a API com limites altos" | y |
| Execução | local e manual | user: "Local, manual" | y |
| Seed | a simulação semeia pela API | user: "A simulação semeia pela API" | y |
| Linguagem | Kotlin | user: "Cria uma branch e um plano para o projeto loadtest em kotlin" | y |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source

## Sources

- `.specs/features/loadtest/request.md` - binding - o pedido
- `packages/infra/CLAUDE.md` e `forum-realm.json` - binding - client `forum-e2e`, usuários de dev e perfil `full`
- AD-033, AD-065, AD-007 - binding - rate limit, audiência do token e Java 26
