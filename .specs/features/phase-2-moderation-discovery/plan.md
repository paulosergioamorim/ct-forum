# Phase 2 - Moderação e descoberta

**Approved**: 2026-12-01 - user: "implemente em 2 subagents em worktrees diferentes. Resolva a ordem de precedência"
**Settled mid-build:** build in two worktrees (user: "implemente em 2 subagents em worktrees diferentes. Resolva a ordem de precedência"). Track A (branch `phase2-a`): S1, S2, S3, S4 in this order, Flyway versions V9 to V19. Track B (branch `phase2-b`): S5, S6 in this order, Flyway versions V20 and up. Merge order: A first, then B rebased on main; on a conflict A wins and B adapts; `ProblemWriter.CODES` and `openapi.json` are merged by hand and regenerated (`./gradlew updateOpenApi`) after the merge
**Review:** sent at 9536777 (base b4813bf)
**Fix pass:** done - three tests that would not fail with the rule wrong now do: criterion 7 (a word only in the body), criterion 40 (a real restricted category, reporters without a course), criterion 51 (two simultaneous DISMISSED, so only the case-level guard can refuse the second); post and comment creation stamp `createdAt` from the injected `Clock` (AD-022). Not changed: search does not match without accents ("calculo" vs "cálculo", no `unaccent`; a product decision, outside the criteria), `CourseTest` criterion 20 clears the shared `course` table (safe while tests run sequentially), the 200-character preview is tested for posts only

## Problem

Hoje o fórum não tem como achar nada fora de um feed de categoria: quem procura um assunto rola categoria por categoria. Moderação só age sobre o que um moderador viu por acaso; ninguém avisa de spam ou ofensa e não há fila. Toda categoria é aberta a todos os cursos, então uma categoria de curso recebe posts de qualquer um. O autor pode editar seu texto para sempre, inclusive trocar o sentido de um post depois que ele recebeu respostas e votos. A fonte é o `ROADMAP.md` (Fase 2) e `request.md`; não há capturas.

Quando isto for entregue: um estudante busca posts por texto (relevância), denuncia post ou comentário com um motivo, escolhe seu curso e só escreve nas categorias abertas ao seu curso, e edita seu texto só nos primeiros 15 minutos. Moderador e admin veem uma fila de itens denunciados (um por conteúdo, com contagem) e resolvem cada um como dispensado ou removido. Toda falha segue `ProblemDetail` com `code` estável.

## Shape

Reutiliza a Fase 1 (`ContentPolicy`, `ContentModerationService`, `ModerationService` e `moderation_action`, `WriteGateFilter`, cursores base64url, `ProblemWriter.CODES`) e a regra AD-021 (sem associações Hibernate; módulos ligados por id e DTO). As regras que mudam resultado rodam onde os testes alcançam: janela de edição, restrição por curso e a máquina de estados da denúncia são funções puras em `ContentPolicy`, `ReportPolicy` com teste unitário; a busca (filtro, `ts_rank`, cursor) e o agrupamento da fila são SQL cobertos por Testcontainers com Postgres real.

1. `PATCH /posts/{id}` e `PATCH /comments/{id}` -> `content` (exists) - `ContentPolicy.requireEditable` soma a janela de 15 min à regra de autoria (S1)
2. `GET /posts/search` -> `content.post` (exists) - consulta `websearch_to_tsquery('portuguese', q)` sobre a coluna gerada a coluna gerada de busca (door 1), só `ACTIVE`, ordena por `ts_rank` e id, lote de autores por `profile` (exists) (S2)
3. `/courses` -> `profile` (exists) - `Course` e `UserProfile.course_id` (door 2); `PATCH /me` aceita `courseId`; `UserProfileDto` ganha `courseId` (S3)
4. `POST /categories`, `PATCH /categories/{id}` -> `content.category` (exists) - guarda a tabela de cursos liberados (door 3); escritas em post, comentário e voto leem o curso do autor em `profile` (exists) e chamam `ContentPolicy.requireCourseAllowed` (S4)
5. `POST /posts/{id}/reports`, `POST /comments/{id}/reports` -> `moderation` (new) - `ReportPolicy`, persiste `Report` no `ReportCase` aberto do alvo, que ela cria se faltar (door 4); pergunta ao `content` (exists) via `ContentModerationService` o autor e o estado do alvo (S5)
6. `GET /moderation/reports`, `POST /moderation/reports/{id}/resolution` -> `moderation` (new) - lista casos por contagem; `DISMISSED` fecha o caso, `ACTIONED` chama `ContentModerationService.remove*` e grava `ModerationAction` na mesma transação (S6)
7. out: JSON, ou `ProblemDetail` com `code` da lista da door 5

```mermaid
flowchart LR
    C[Cliente] -->|1. PATCH com janela| K[content exists]
    C -->|2. GET search| K
    C -->|3. PATCH /me courseId, /courses| P[profile exists]
    C -->|4. escrita em categoria| K
    K -->|4. curso do autor| P
    C -->|5. POST reports| R[moderation new]
    R -->|5. autor e estado do alvo| K
    C -->|6. GET fila, POST resolution| R
    R -->|6. remove*| K
    K --> DB[(PostgreSQL exists)]
    P --> DB
    R --> DB
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `edit` de post e comentário passa a falhar com 422 depois de 15 min (quem lê hoje: `PostService.edit`, `CommentService.edit`); `UserProfileDto` e `MeResponse` ganham `courseId` (hoje lê: `MeController`, `WriteGateFilter`, lote de autores) |
| stored data | `post.search_vector` coluna gerada preenchida pelo Postgres para as linhas existentes, sem backfill manual; `user_profile.course_id` nullable (linhas existentes ficam `NULL`); categorias existentes ficam sem linha em `category_course`, isto é, abertas |
| code | `CategoryResponse` ganha `allowedCourseIds`; `CreateCategoryRequest` e `UpdateCategoryRequest` ganham `allowedCourseIds` opcional; `ProblemWriter.CODES` ganha os códigos novos (door 5) |
| readers | a SPA da Fase 4 e a página `/docs` (Scalar), que lê o `openapi.json` |

```mermaid
erDiagram
    Course ||--o{ UserProfile : "escolhido por (course_id)"
    Course ||--o{ CategoryCourse : "libera"
    Category ||--o{ CategoryCourse : "restringe a"
    Category ||--o{ Post : "agrupa"
    ReportCase ||--o{ Report : "agrupa"
    UserProfile ||--o{ Report : "denuncia (reporter_sub)"
    Post ||--o{ ReportCase : "alvo (target_id)"
    Comment ||--o{ ReportCase : "alvo (target_id)"
```

New: `Course`, `CategoryCourse`, `ReportCase`, `Report`, `UserProfile.course_id`, `Post.search_vector`. One-way constraints: `report` única por `(case target, reporter_sub)` e `report_case` única aberta por alvo (door 4); `search_vector` com config `portuguese` (door 1).

```mermaid
stateDiagram-v2
    [*] --> OPEN : primeira denúncia de um alvo sem caso aberto
    OPEN --> OPEN : nova denúncia (contagem sobe)
    OPEN --> RESOLVED : DISMISSED (nada acontece)
    OPEN --> RESOLVED : ACTIONED (conteúdo removido)
    RESOLVED --> [*]
```

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /api/v1/posts/search` | query `q`, `categoryId?`, `cursor?`, `limit?` | `{items:[{id,title,categoryId,author,score,createdAt}], nextCursor}` | 200, 400 `validation_failed` / `invalid_cursor`, 401 | qualquer logado |
| `GET /api/v1/courses` | - | `[{id,name}]` | 200, 401 | qualquer logado |
| `POST /api/v1/courses` | `{name}` | `{id,name}` | 201, 400, 409 `course_name_taken`, 401, 403 | `ADMIN` |
| `PATCH /api/v1/courses/{id}` | `{name}` | `{id,name}` | 200, 400, 404 `course_not_found`, 409 `course_name_taken`, 401, 403 | `ADMIN` |
| `PATCH /api/v1/me` | `{nickname?, courseId?}` (já existe; ganha `courseId`) | `MeResponse` com `courseId` | 200, 400, 404 `course_not_found`, 409 `nickname_taken`, 401, 403 `user_banned` | qualquer logado |
| `POST /api/v1/categories`, `PATCH /api/v1/categories/{id}` | ganham `allowedCourseIds?` (lista de ids de curso) | `CategoryResponse` com `allowedCourseIds` | como hoje, mais 404 `course_not_found` | `ADMIN` |
| `POST /api/v1/posts/{id}/reports`, `POST /api/v1/comments/{id}/reports` | `{reason, details?}` | vazio | 204, 400, 404 `post_not_found`/`comment_not_found`, 409 `content_removed` / `already_reported`, 403 `cannot_report_own` / `user_banned`, 401 | qualquer logado, banido não |
| `GET /api/v1/moderation/reports` | `status?` (`OPEN` padrão, `RESOLVED`), `cursor?`, `limit?` | `{items:[{id,targetType,targetId,targetStatus,preview,reportCount,reasons,firstReportedAt,lastReportedAt,status,resolution?,resolvedAt?}], nextCursor}` | 200, 400, 401, 403 | `MODERATOR`, `ADMIN` |
| `POST /api/v1/moderation/reports/{id}/resolution` | `{outcome, reason?}` | vazio | 204, 400, 404 `report_not_found`, 409 `report_already_resolved` / `content_removed`, 401, 403 | `MODERATOR`, `ADMIN` |

Mudam também as rotas existentes que escrevem em categoria restrita: `POST /categories/{id}/posts`, `POST /posts/{id}/comments`, `PUT /posts/{id}/vote`, `PUT /comments/{id}/vote` ganham 403 `course_not_allowed`.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. Busca | `post.search_vector tsvector GENERATED ALWAYS AS (to_tsvector('portuguese', title \|\| ' ' \|\| body)) STORED` + `GIN`; consulta `websearch_to_tsquery('portuguese', :q)`; cursor base64url `rank:id` (AD-020) | `ILIKE '%q%'`: sem relevância e varre a tabela; coluna mantida por trigger ou pelo código: pode divergir do texto; config `simple`: sem radical, "aulas" não acha "aula"; `OFFSET`: custo cresce com a página |
| 2. Curso | tabela `course(id uuid pk, name text unique case-insensitive)` e `user_profile.course_id uuid NULL`, sem FK entre módulos (AD-021); curso não se apaga | claim do Keycloak: o estudante não troca e exige mapper (user, rodada 1); lista fixa em código: curso novo exige deploy |
| 3. Restrição | `category_course(category_id uuid, course_id uuid, PK (category_id, course_id))`, sem linha = categoria aberta; sem `@ElementCollection` (AD-021) | coluna `uuid[]` na categoria: sem integridade nem consulta por curso; flag `restricted`: dois estados para a mesma coisa |
| 4. Denúncia | `report_case(id uuid pk, target_type text, target_id uuid, status text, resolution text null, resolved_by uuid null, resolved_at timestamptz null, created_at)` com índice único parcial `(target_type, target_id) WHERE status = 'OPEN'`; `report(id uuid pk, case_id uuid, reporter_sub uuid, reason text, details text null, created_at)` com `UNIQUE (reporter_sub, target_type, target_id)` (colunas `target_*` copiadas no `report` para a unicidade valer entre casos) | uma linha por denúncia sem caso: a fila precisa agrupar em toda leitura e não há id para resolver; unicidade só dentro do caso: o mesmo usuário denuncia de novo depois de dispensado, o que o usuário vetou (1 por alvo) |
| 5. Códigos de erro | `course_not_found`, `course_name_taken`, `course_not_allowed`, `edit_window_closed`, `cannot_report_own`, `already_reported`, `report_not_found`, `report_already_resolved` em `ProblemWriter.CODES` e no OpenAPI | códigos genéricos (`conflict`): o cliente não distingue o caso |

- Nada mais nesta mudança é difícil de reverter. `reason` e `outcome` são texto sem `CHECK` (AD-011), como `action`.

## Criteria

### S1: Janela de edição (P1)

O autor edita post e comentário só nos 15 minutos seguintes à criação; apagar continua livre.

**Acceptance Criteria**

1. WHEN o autor edita seu post `ACTIVE` até 15 min depois de `createdAt` THEN the system SHALL aceitar a edição como hoje
   - 14 min 59 s → 200; exatamente 15 min 00 s → 200
2. IF o autor edita seu post 15 min 01 s ou mais depois de `createdAt` THEN the system SHALL responder 422 `edit_window_closed` e não alterar o post
   - 15 min 01 s → 422; edição anterior (`editedAt` preenchido) não amplia a janela: conta sempre de `createdAt`
3. WHEN o autor edita seu comentário `ACTIVE` dentro de 15 min THEN the system SHALL aceitar; depois disso SHALL responder 422 `edit_window_closed` (mesmos limites do critério 1 e 2)
4. WHEN o autor apaga seu post ou comentário `ACTIVE` em qualquer momento THEN the system SHALL apagar como hoje (a janela não vale para apagar)
   - criado há 2 dias → 204
5. IF quem edita não é o autor THEN the system SHALL manter 403 `not_author` antes de qualquer checagem de janela; IF o conteúdo não está `ACTIVE` THEN SHALL manter 409 `content_removed` antes da janela
   - não autor com post de 1 dia → 403 `not_author`, não 422
6. The system SHALL medir a janela por um `Clock` injetável e por uma constante única de 15 min em `ContentPolicy`, coberta por teste unitário com relógio fixo

### S2: Busca de posts (P1)

Qualquer logado acha posts por texto, em ordem de relevância.

**Acceptance Criteria**

7. WHEN um logado chama `GET /posts/search?q=aula` THEN the system SHALL devolver os posts `ACTIVE` cujo título ou corpo casam com a consulta em português, ordenados por `ts_rank` decrescente e, em empate, por id decrescente
   - post com "aulas de cálculo" aparece para `q=aula` (radical); post só com "calendário" não
8. WHEN `categoryId` vem informado THEN the system SHALL devolver só posts dessa categoria; IF a categoria não existe THEN SHALL responder 404 `category_not_found`
9. The system SHALL excluir da busca posts `DELETED_BY_AUTHOR` e `REMOVED_BY_MODERATOR`, e SHALL manter posts de autor banido
   - post removido ontem → fora; post de banido → dentro
10. WHEN o texto de um post é editado THEN the system SHALL buscá-lo pelo texto novo na requisição seguinte e não pelo antigo
11. IF `q` falta, vazio após `trim`, ou tem menos de 2 ou mais de 100 caracteres THEN the system SHALL responder 400 `validation_failed`
    - `"a"` → 400; `"  "` → 400; 100 caracteres → 200; 101 → 400
12. WHEN há mais resultados que `limit` THEN the system SHALL devolver `nextCursor` base64url `rank:id` e a página seguinte SHALL continuar sem repetir nem pular; `limit` padrão 20, máximo 50; IF o cursor tem forma errada THEN SHALL responder 400 `invalid_cursor`
13. WHEN nada casa THEN the system SHALL responder 200 com `items` vazio e `nextCursor` nulo
14. The system SHALL resolver os apelidos dos autores de uma página com um número fixo de consultas, qualquer que seja o tamanho da página (teste de contagem de statements)
15. IF não há token THEN the system SHALL responder 401

### S3: Cursos (P1)

O admin mantém a lista de cursos e o estudante escolhe o seu.

**Acceptance Criteria**

16. WHEN um `ADMIN` chama `POST /courses` com `name` de 3 a 80 caracteres após `trim` THEN the system SHALL responder 201 com `{id, name}`
    - `"ADS"` → 201; `"AB"` → 400; 81 caracteres → 400
17. IF o nome já existe sem diferenciar maiúsculas THEN the system SHALL responder 409 `course_name_taken`
    - `"Direito"` e `"direito"` → 409 na segunda
18. WHEN um `ADMIN` chama `PATCH /courses/{id}` com `name` novo THEN the system SHALL renomear e responder 200; IF o curso não existe THEN SHALL responder 404 `course_not_found`; IF o nome é de outro curso THEN SHALL responder 409 `course_name_taken`
19. IF `STUDENT` ou `MODERATOR` chama `POST` ou `PATCH` de `/courses` THEN the system SHALL responder 403 `forbidden`
20. WHEN qualquer logado chama `GET /courses` THEN the system SHALL devolver todos os cursos, em ordem alfabética sem diferenciar maiúsculas; 200 com lista vazia quando não há curso
21. WHEN um logado chama `PATCH /me` com `courseId` de um curso existente THEN the system SHALL gravar e devolver `courseId` em `MeResponse`; `GET /me` devolve `courseId` (nulo para quem nunca escolheu)
22. IF `courseId` não existe THEN the system SHALL responder 404 `course_not_found` e não alterar o perfil
23. WHEN `PATCH /me` vem só com `nickname` THEN the system SHALL manter o curso; WHEN vem só com `courseId` THEN SHALL manter o apelido (`null` ou ausente = não muda, AD-013); IF vem sem nenhum dos dois THEN SHALL responder 400 `validation_failed`
24. WHILE o usuário está banido, WHEN chama `PATCH /me` THEN the system SHALL responder 403 `user_banned` como toda escrita (AD-010)

### S4: Categoria restrita por curso (P1)

Categoria pode ser aberta a uma lista de cursos; quem não é do curso lê, mas não escreve.

**Acceptance Criteria**

25. WHEN um `ADMIN` cria ou edita categoria com `allowedCourseIds` THEN the system SHALL gravar a lista (substitui a anterior) e devolvê-la em `CategoryResponse.allowedCourseIds`; `[]` torna a categoria aberta; campo ausente no `PATCH` mantém a lista
26. IF algum id de `allowedCourseIds` não existe THEN the system SHALL responder 404 `course_not_found` e não gravar nada
    - dois ids, um desconhecido → 404 e a lista antiga fica
27. WHEN a categoria é restrita e um `STUDENT` cujo `courseId` está na lista cria post, comenta num post dela ou vota em post ou comentário dela THEN the system SHALL aceitar como hoje
28. IF a categoria é restrita e o `STUDENT` tem outro curso, ou nenhum, e tenta criar post, comentar ou votar nela THEN the system SHALL responder 403 `course_not_allowed` e não gravar nada
    - sem curso → 403; curso fora da lista → 403; categoria sem linha em `category_course` → aceito para todos
29. WHEN `MODERATOR` ou `ADMIN` escreve numa categoria restrita THEN the system SHALL aceitar sem olhar o curso
30. WHEN o autor edita ou apaga o próprio post ou comentário numa categoria restrita, mesmo depois de trocar de curso THEN the system SHALL aceitar (a restrição vale só para criar post, comentar e votar)
31. WHEN qualquer logado lê categoria restrita, o feed, post, comentários ou busca dela THEN the system SHALL responder como numa categoria aberta
32. The system SHALL decidir a restrição em `ContentPolicy.requireCourseAllowed(allowedCourseIds, actorCourseId, isStaff)`, função pura coberta por teste unitário, e SHALL ler o curso do autor por um lote em `ProfileService` sem uma consulta por linha
33. IF o usuário está banido THEN the system SHALL manter 403 `user_banned` antes de `course_not_allowed` (AD-010)

### S5: Denunciar conteúdo (P1)

Um usuário denuncia post ou comentário; várias denúncias do mesmo alvo caem num só caso aberto.

**Acceptance Criteria**

34. WHEN um logado chama `POST /posts/{id}/reports` ou `/comments/{id}/reports` com `reason` em `SPAM`, `OFFENSIVE`, `OFF_TOPIC`, `OTHER` e `details` opcional de até 300 caracteres após `trim` THEN the system SHALL responder 204 e registrar a denúncia
    - `details` com 300 → 204; 301 → 400; ausente → 204
35. IF `reason` falta ou não é um dos quatro THEN the system SHALL responder 400 `validation_failed`
36. WHEN o alvo não tem caso `OPEN` THEN the system SHALL abrir um; WHEN já tem THEN SHALL juntar a denúncia ao mesmo caso; The system SHALL manter no máximo um caso `OPEN` por alvo, mesmo com duas denúncias simultâneas de usuários diferentes (índice único parcial, door 4; teste de concorrência com barreira)
37. IF o mesmo usuário denuncia o mesmo alvo outra vez THEN the system SHALL responder 409 `already_reported`, inclusive depois que o caso foi resolvido, e não mudar a contagem
    - segunda denúncia no mesmo caso → 409; denúncia nova do mesmo usuário depois de `DISMISSED` → 409
38. IF o usuário denuncia o próprio post ou comentário THEN the system SHALL responder 403 `cannot_report_own`
39. IF o alvo não existe THEN the system SHALL responder 404 `post_not_found` ou `comment_not_found`; IF o alvo não está `ACTIVE` THEN SHALL responder 409 `content_removed`
40. WHEN o alvo está numa categoria restrita e o denunciante não é do curso THEN the system SHALL aceitar a denúncia (denunciar não é contribuir)
41. WHILE o usuário está banido, WHEN denuncia THEN the system SHALL responder 403 `user_banned` antes de qualquer outra checagem (AD-010)
42. IF não há token THEN the system SHALL responder 401
43. WHEN um novo usuário denuncia um alvo cujo caso anterior foi `RESOLVED` THEN the system SHALL abrir um caso novo `OPEN` (contagem recomeça em 1)

### S6: Fila e resolução (P1)

Moderador e admin leem a fila e resolvem cada caso.

**Acceptance Criteria**

44. WHEN `MODERATOR` ou `ADMIN` chama `GET /moderation/reports` THEN the system SHALL devolver os casos `OPEN`, um por alvo, ordenados por `reportCount` decrescente e, em empate, por id decrescente, com `reasons` (contagem por motivo), `firstReportedAt`, `lastReportedAt`, `targetStatus` e `preview`
    - alvo com 3 denúncias antes de alvo com 2; `reasons: {"SPAM": 2, "OFFENSIVE": 1}`
45. The system SHALL preencher `preview` com o título (post) e os primeiros 200 caracteres do corpo, ou os primeiros 200 do comentário, quando o alvo está `ACTIVE`, e SHALL deixá-lo nulo quando o alvo foi apagado ou removido (a moderação lê o motivo da remoção em `moderation_action`); autor e denunciantes não aparecem na resposta
46. WHEN `status=RESOLVED` THEN the system SHALL devolver os casos resolvidos, mais recentes primeiro, com `resolution` e `resolvedAt`; IF `status` é outro valor THEN SHALL responder 400 `validation_failed`
47. WHEN há mais itens que `limit` THEN the system SHALL devolver `nextCursor` base64url e continuar sem repetir nem pular; padrão 20, máximo 50; cursor com forma errada → 400 `invalid_cursor`; fila vazia → 200 com `items` vazio. A fila `OPEN` pagina por cursor `count:id` sobre contagem mutável, com a mesma ressalva do `top` (AD-020)
48. WHEN `outcome` é `DISMISSED` THEN the system SHALL fechar o caso como `RESOLVED` com `resolution` `DISMISSED`, `resolvedBy` e `resolvedAt`, sem tocar no conteúdo, e responder 204; `reason` é ignorado
49. WHEN `outcome` é `ACTIONED` com `reason` de 3 a 300 caracteres após `trim` THEN the system SHALL remover o alvo pelo fluxo existente (status `REMOVED_BY_MODERATOR`), gravar a `ModerationAction` de remoção com o motivo e fechar o caso `RESOLVED`/`ACTIONED`, tudo na mesma transação, e responder 204
50. IF `outcome` falta ou não é `DISMISSED`/`ACTIONED`, ou `outcome` é `ACTIONED` sem `reason` válido THEN the system SHALL responder 400 `validation_failed` e não alterar nada
51. IF o caso já está `RESOLVED` THEN the system SHALL responder 409 `report_already_resolved`; IF duas resoluções simultâneas chegam ao mesmo caso THEN SHALL aceitar uma só e gravar uma só `ModerationAction` (UPDATE condicional, AD-012; teste com barreira)
52. IF o caso não existe THEN the system SHALL responder 404 `report_not_found`
53. IF `outcome` é `ACTIONED` e o alvo já não está `ACTIVE` THEN the system SHALL responder 409 `content_removed` e manter o caso `OPEN`; `DISMISSED` continua possível
54. IF `STUDENT` chama qualquer rota de `/moderation/reports` THEN the system SHALL responder 403 `forbidden`; sem token, 401
55. WHILE o moderador está banido, WHEN resolve THEN the system SHALL responder 403 `user_banned` (AD-010)
56. The system SHALL montar a página da fila (previews dos alvos, contagens e motivos) com um número fixo de consultas, qualquer que seja o tamanho da página (teste de contagem de statements)

## Out of scope

| Excluded | Why |
| --- | --- |
| Denunciar usuário, ou denunciar conteúdo já removido | só post e comentário `ACTIVE` (user, rodada 2) |
| Banir na mesma ação da resolução | ban segue como ação separada (user: "Dispensar ou remover") |
| Avisar o denunciante do resultado, ou reputação de denunciante | notificações são Fase 3 |
| Pesquisa em comentários, filtros por autor ou data, destaque do trecho, sugestão de termos | user: busca só de posts por relevância |
| Esconder posts de banido na busca | user: banimento não esconde conteúdo antigo |
| Apagar ou arquivar curso, mover estudante de curso por admin | curso só se cria e renomeia; estudante escolhe sozinho (user, rodada 3) |
| Restrição de leitura por curso, categoria visível só ao curso | user: restrição só de escrita |
| Verificar o curso declarado (SSO da universidade) | fora do escopo do projeto por ora |
| Ajustar a janela de edição por categoria, ou por papel | uma constante de 15 min para todos |
| Retomar o caso quando o conteúdo é removido por outra via | o caso fica `OPEN` e a moderação o dispensa (critério 53) |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Fonte do curso | tabela da API, `PATCH /me` | user: "Tabela da API (Recomendado)" | y |
| Alcance da restrição | só escrever (post, comentário, voto); staff ignora | user: "Só escrever (Recomendado)" | y |
| Resolução da denúncia | `DISMISSED` ou `ACTIONED`, ciclo `OPEN → RESOLVED` | user: "Dispensar ou remover (Recomendado)" | y |
| Janela de edição | 15 min, só edição, constante | user: "Editar 15 min, apagar sempre (Recomendado)" | y |
| Escopo da busca | posts, relevância, `portuguese`, filtro por categoria opcional | user: "Posts, por relevância (Recomendado)" | y |
| Banido na busca | posts antigos continuam visíveis | user: "Continuam visíveis (Recomendado)" | y |
| Regras da denúncia | 4 motivos, 1 por usuário e alvo, fila agrupada por alvo, mais denunciado primeiro | user: "Post/comentário, 1 por usuário (Recomendado)" | y |
| Cursos | CRUD mínimo do admin, um curso por estudante, categoria com lista de cursos | user: "CRUD mínimo do admin (Recomendado)" | y |
| Quem define o curso | o estudante, sem limite de trocas; restrição autodeclarada | user: "Estudante escolhe, sem limite (Recomendado)" | y |
| Nome do curso | 3-80 caracteres após `trim`, único sem diferenciar maiúsculas | mesma regra de unicidade do apelido | n |
| Tamanho de `q` | 2-100 caracteres após `trim`; `websearch_to_tsquery` (aceita aspas e `-`, nunca erra a sintaxe) | evita consulta vazia e erro de sintaxe do `to_tsquery` | n |
| Janela de edição conta de `createdAt` | edição não prorroga | simples e à prova de abuso | n |
| Tamanho de página | padrão 20, máximo 50 | igual ao feed (Fase 1) | n |
| Resolver caso de alvo já removido | `ACTIONED` falha com 409, `DISMISSED` funciona | reaproveita a regra de remoção existente | n |
| Denunciar na categoria restrita | qualquer logado denuncia, do curso ou não | denunciar não é contribuir | n |
| Preview na fila | 200 caracteres; nulo se removido | moderador decide sem abrir o post; conteúdo removido não reaparece | n |
| `ACTIONED` não grava `Report` à parte | o motivo vai para `moderation_action` (AD-011), o caso guarda só `resolution` | um lugar para o motivo | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source

## Sources

- `ROADMAP.md`, Fase 2 - binding - busca full-text, denúncias e fila, restrição por curso, janela de edição
- `.specs/features/phase-2-moderation-discovery/request.md` - binding - pedido e respostas das rodadas 1 a 3
