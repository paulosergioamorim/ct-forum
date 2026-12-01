# Phase 1 - MVP

**Approved**: 2026-12-01 - user: "Aprovado, pode começar"
**Settled mid-build:** ids: "Por que não padronizar para isto" (id atribuído na entidade, `private val id: UUID = UuidVersion7Strategy.INSTANCE.generateUuid(null)`), feito como `UuidEntity` (AD-018)
**Review:** sent at 396dc58 (base 5d135f6)
**Fix pass:** done - criterion 43 now holds for real: the ban check is a security filter before authorization (`WriteGateFilter`, rule in the pure `ProfilePolicy` with unit tests), so a banned student gets `user_banned` on admin and moderation routes too; the coverage test uses a STUDENT-only token; added the statement-count test for `top` (criterion 23); documented that F1-S7 is S7 and S8. Not changed: `top` pages are a keyset on a mutable score (accepted, AD-020); the comment-versus-concurrent-removal race (a comment can land under content removed a moment before, harmless to reads); the width of the comment list (plan trade-off); a non-author sending an empty PATCH gets 403 before 400 (criterion 14 speaks of the author)

## Problem

Hoje a API só sabe dizer quem é o usuário logado (`GET /me`). Não existe categoria, post, comentário, voto nem moderação: um estudante autenticado não tem nada para fazer e um moderador não tem como agir. A Fase 2 em diante (busca, denúncias, `hot`, SPA) não tem sobre o que se apoiar. A fonte é o `ROADMAP.md` (Fase 1, F1-S1 a F1-S7) e `request.md`; não há capturas.

Quando isto for entregue: um estudante logado troca o apelido, lê as categorias, publica um post de texto, comenta em árvore (até 6 níveis), vota e pagina o feed por `new` e `top`. Editar e apagar vale só para o próprio conteúdo. Um moderador ou admin remove posts e comentários e bane ou desbane usuários; o banido continua lendo, mas não escreve nem vota. Toda falha vem como `ProblemDetail` com `code` estável.

## Shape

Reutiliza a Fase 0 (Resource Server, `ProblemWriter`, `ProfileService`/`UserProfileDto`, Testcontainers, `ModularityTest`) e a regra AD-008: dois módulos novos, `content` e `moderation`, ligados ao `profile` só por DTO e por id. As regras que mudam resultado rodam onde os testes alcançam: `ContentPolicy` (autoria, estado, profundidade) e `ModerationPolicy` são funções puras com teste unitário; filtro por período, ordenação, cursor e `score` são SQL cobertos por Testcontainers com Postgres real; o bloqueio de banido é uma única checagem síncrona (AD-008 §5).

1. request com JWT -> `security` (exists) - 401 sem token, 403 por papel (`ADMIN` em categorias, `MODERATOR`/`ADMIN` em `/moderation/**`); entrega ao controller
2. `content` controllers (door 1) -> `profile` (exists) - `WriteGateFilter` (filtro de segurança depois do token e antes da autorização, AD-010) chama `ProfileService.ensureProfile` em todo método que não é `GET`; se o `UserProfileDto` vem com `banned`, a escrita falha com 403 `user_banned` antes da validação do corpo e de qualquer outra checagem; também cria o perfil de quem nunca chamou `/me`
3. `content` (door 1) - `ContentPolicy` decide autoria, estado e profundidade; persiste `Category`, `Post`, `Comment`, `PostVote`, `CommentVote` (doors 2 a 5); o voto troca o valor e ajusta `score` na mesma transação
4. leituras de `content` -> `profile` (exists) - um lookup em lote `findDtos(subs)` resolve o apelido dos autores de toda a página (door 7)
5. `moderation` (door 1) controllers -> `content` (exists após S3) `ContentModerationService.remove*` e `profile` (exists) `ProfileService.ban/unban`; grava `ModerationAction` com o motivo
6. out: corpo JSON, ou `ProblemDetail` com `code` da lista da door 7

```mermaid
flowchart LR
    C[Client SPA ou Scalar] -->|1. Bearer JWT| S[security exists]
    S -->|2. autenticado| K[content controllers door 1]
    S -->|5. MODERATOR/ADMIN| M[moderation controllers door 1]
    K -->|2. ensureProfile / banned?| P[profile exists]
    K -->|3. regra + SQL| DB[(PostgreSQL exists)]
    K -->|4. findDtos| P
    M -->|5. remove*| CS[content service door 1]
    M -->|5. ban / unban| P
    M -->|5. ModerationAction| DB
    CS --> DB
    P --> DB
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `UserProfileDto` e `MeResponse` ganham `banned`; o `WriteGateFilter` passa a ser a porta de toda escrita (chama `ProfileService.ensureProfile`). Quem lê hoje: só `MeController` |
| stored data | `user_profile.banned_at` nullable (linhas existentes ficam `NULL`, sem backfill); seis tabelas novas (doors 1 a 5) |
| code | `GET /api/v1/admin/ping` e `AdminController` saem (a Fase 0 os marcou como provisórios); a prova de RBAC passa para `POST /categories` com `student` e `moderator` recebendo 403 |
| readers | a SPA da Fase 4 e a página `/docs` (Scalar), que lê o `openapi.json` |

```mermaid
erDiagram
    UserProfile ||--o{ Post : "escreve (author_sub)"
    UserProfile ||--o{ Comment : "escreve (author_sub)"
    UserProfile ||--o{ PostVote : "vota"
    UserProfile ||--o{ CommentVote : "vota"
    Category ||--o{ Post : "agrupa"
    Post ||--o{ Comment : "recebe"
    Comment ||--o{ Comment : "responde (parent_id)"
    Post ||--o{ PostVote : "recebe"
    Comment ||--o{ CommentVote : "recebe"
    UserProfile ||--o{ ModerationAction : "executa (actor_sub)"
```

New: `Category`, `Post`, `Comment`, `PostVote`, `CommentVote`, `ModerationAction`; `UserProfile` ganha `banned_at`. Entre módulos só há ids, sem FK de `Post.author_sub` para `user_profile` (AD-008 §2). One-way constraints: um voto por usuário e alvo, `depth` entre 1 e 6, `lower(name)` e `lower(slug)` únicos (doors 1 a 5).

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : criado
    ACTIVE --> DELETED_BY_AUTHOR : autor apaga
    ACTIVE --> REMOVED_BY_MODERATOR : moderador remove
```

`DELETED_BY_AUTHOR` e `REMOVED_BY_MODERATOR` são finais, para post e comentário. O usuário tem o ciclo próprio: `ACTIVE --> BANNED` (moderador bane) e `BANNED --> ACTIVE` (moderador desbane).

## Surface

Prefixo `/api/v1` na classe (convenção do `CLAUDE.md`). `Who` abaixo diz quem pode chamar; sem token é sempre 401 `unauthenticated`. Em toda rota de escrita, banido recebe 403 `user_banned`.

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /me` | - | `{id, nickname, roles, banned}` | `200`, `401 unauthenticated` | any authenticated |
| `PATCH /me` | `{nickname}` | `{id, nickname, roles, banned}` | `200`, `400 validation_failed`, `409 nickname_taken`, `403 user_banned` | any authenticated |
| `GET /categories` | - | `[{id, name, slug, description}]` | `200`, `401 unauthenticated` | any authenticated |
| `POST /categories` | `{name, slug, description?}` | `Category` | `201`, `400`, `409 category_name_taken`, `409 category_slug_taken`, `403 forbidden` | `ADMIN` |
| `PATCH /categories/{id}` | `{name?, description?}` | `Category` | `200`, `400`, `404 category_not_found`, `409 category_name_taken`, `403 forbidden` | `ADMIN` |
| `POST /categories/{id}/posts` | `{title, body?}` | `Post` | `201`, `400`, `404 category_not_found`, `403 user_banned` | any authenticated |
| `GET /categories/{id}/posts?sort&period&cursor&limit` | - | `{items: [PostSummary], nextCursor}` | `200`, `400 validation_failed`, `400 invalid_cursor`, `404 category_not_found` | any authenticated |
| `GET /posts/{id}` | - | `Post` | `200`, `404 post_not_found` | any authenticated |
| `PATCH /posts/{id}` | `{title?, body?}` | `Post` | `200`, `400`, `403 not_author`, `404 post_not_found`, `409 content_removed`, `403 user_banned` | the author |
| `DELETE /posts/{id}` | - | - | `204`, `403 not_author`, `404 post_not_found`, `409 content_removed`, `403 user_banned` | the author |
| `POST /posts/{id}/comments` | `{body, parentId?}` | `Comment` | `201`, `400`, `404 post_not_found`, `404 comment_not_found`, `409 content_removed`, `422 max_depth_exceeded`, `403 user_banned` | any authenticated |
| `GET /posts/{id}/comments?cursor&limit` | - | `{items: [Comment com replies], nextCursor}` | `200`, `400 validation_failed`, `400 invalid_cursor`, `404 post_not_found` | any authenticated |
| `PATCH /comments/{id}` | `{body}` | `Comment` | `200`, `400`, `403 not_author`, `404 comment_not_found`, `409 content_removed`, `403 user_banned` | the author |
| `DELETE /comments/{id}` | - | - | `204`, `403 not_author`, `404 comment_not_found`, `409 content_removed`, `403 user_banned` | the author |
| `PUT /posts/{id}/vote` | `{value}` (1 ou -1) | `{score, myVote}` | `200`, `400 validation_failed`, `404 post_not_found`, `409 content_removed`, `403 user_banned` | any authenticated |
| `DELETE /posts/{id}/vote` | - | `{score, myVote}` | `200`, `404 post_not_found`, `409 content_removed`, `403 user_banned` | any authenticated |
| `PUT /comments/{id}/vote` | `{value}` (1 ou -1) | `{score, myVote}` | `200`, `400 validation_failed`, `404 comment_not_found`, `409 content_removed`, `403 user_banned` | any authenticated |
| `DELETE /comments/{id}/vote` | - | `{score, myVote}` | `200`, `404 comment_not_found`, `409 content_removed`, `403 user_banned` | any authenticated |
| `PUT /moderation/users/{sub}/ban` | `{reason}` | - | `204`, `400`, `404 user_not_found`, `422 cannot_ban_self`, `403 forbidden`, `403 user_banned` | `MODERATOR`, `ADMIN` |
| `DELETE /moderation/users/{sub}/ban` | - | - | `204`, `404 user_not_found`, `403 forbidden`, `403 user_banned` | `MODERATOR`, `ADMIN` |
| `POST /moderation/posts/{id}/removal` | `{reason}` | - | `204`, `400`, `404 post_not_found`, `409 content_removed`, `403 forbidden`, `403 user_banned` | `MODERATOR`, `ADMIN` |
| `POST /moderation/comments/{id}/removal` | `{reason}` | - | `204`, `400`, `404 comment_not_found`, `409 content_removed`, `403 forbidden`, `403 user_banned` | `MODERATOR`, `ADMIN` |
| `GET /admin/ping` | - | - | removida; passa a ser `404 not_found` | - |

`Post`: `{id, categoryId, title, body, author: {id, nickname}, score, myVote, status, createdAt, editedAt}`. `PostSummary`: o mesmo sem `body`. `Comment`: `{id, postId, parentId, depth, body, author, score, myVote, status, createdAt, editedAt, replies}`; `replies` só vem na listagem. Com `status` diferente de `ACTIVE`, `title`, `body` e `author` vêm `null`.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. Módulos e migrations | `content` e `moderation` novos (AD-008). Migrations reservadas: `V2__user_profile_ban.sql` (`banned_at`), `V3__moderation_action.sql`, `V4__category.sql`, `V5__post.sql`, `V6__comment.sql`, `V7__post_vote.sql`, `V8__comment_vote.sql`. Cada fatia usa só o seu número | numerar na hora do merge: duas worktrees criariam o mesmo `V2` e um banco de dev que já aplicou a migration "de cima" recusaria a "de baixo" |
| 2. Ids | UUID v7 atribuído na construção da entidade, por `shared.UuidEntity` (`UuidVersion7Strategy` do Hibernate, AD-018), `uuid` no banco. A ordem de `id` é a ordem de criação e o cursor de `new` depende dela | UUID v4: perde a ordem temporal e obrigaria a um índice extra em `created_at`; biblioteca externa de UUID v7: dependência nova sem necessidade. Se o Hibernate 7 não gerar v7, o builder registra um AD e escolhe a biblioteca |
| 3. Árvore de comentários | `comment(id, post_id, parent_id null, root_id, depth smallint CHECK (depth BETWEEN 1 AND 6), ...)`. Raiz tem `parent_id` nulo e `root_id = id`. A listagem pagina as raízes por `id` e carrega as subárvores com `WHERE root_id IN (:ids) ORDER BY id`, montando a árvore em memória | `ltree`: exige `CREATE EXTENSION`, tipo customizado no Hibernate e só ajuda em consulta de subárvore, que a Fase 1 não tem; CTE recursiva: `root_id` evita a recursão. Comentário nunca muda de pai, então o custo de mover não existe |
| 4. Votos | duas tabelas, `post_vote(user_sub, post_id, value smallint CHECK (value IN (-1, 1)), created_at, PRIMARY KEY (user_sub, post_id), FOREIGN KEY (post_id))` e `comment_vote` igual. `post.score` e `comment.score` são `int NOT NULL DEFAULT 0` alterados por `UPDATE ... SET score = score + :delta` na mesma transação do voto | tabela única com `target_type` e `target_id`: sem FK, aceita voto em alvo que não existe; ler e gravar o score pela entidade: perde atualização sob concorrência sem `@Version` |
| 5. Estado e moderação | `status text CHECK (status IN ('ACTIVE','DELETED_BY_AUTHOR','REMOVED_BY_MODERATOR'))` em `post` e `comment`. `user_profile.banned_at timestamptz null`. `moderation_action(id, actor_sub, action, target_type, target_id, reason, created_at)` guarda ban, desbanimento e remoção; o motivo só existe aqui | motivo na própria linha do post: vazaria para a resposta pública; apagar a linha: quebra a árvore e perde os votos |
| 6. Paginação | cursor opaco, base64url de `(chave, id)`. `new`: `ORDER BY id DESC`. `top`: `ORDER BY score DESC, id DESC`, filtrado por `created_at >= now() - período`. Padrão `limit=20`, máximo 50 | `OFFSET`: repete ou pula itens quando entra post novo durante a leitura |
| 7. Contrato de erro e de forma | novo tipo `ApiException(status, code, detail)` em `shared`, tratado em `ApiExceptionHandler`, com os códigos novos na lista do OpenAPI: `nickname_taken`, `category_not_found`, `category_name_taken`, `category_slug_taken`, `post_not_found`, `comment_not_found`, `user_not_found`, `not_author`, `user_banned`, `content_removed`, `max_depth_exceeded`, `cannot_ban_self`, `invalid_cursor`. Status de conteúdo: `ACTIVE`, `DELETED_BY_AUTHOR`, `REMOVED_BY_MODERATOR`. Autor público: `{id, nickname}` com `id` = `sub` | códigos só por status HTTP: a SPA não distingue 403 `not_author` de 403 `user_banned` |

- Nothing else in this change is hard to reverse

## Build waves

Uma worktree por agent, no máximo 2 ao mesmo tempo. Cada agent segue o `tlc-spec-lean` para as suas fatias: um commit por fatia, com a fatia e os critérios no corpo. A migration de cada um usa só o número reservado na door 1, e o `openapi.json` é regenerado com `./gradlew updateOpenApi` depois de cada merge, nunca resolvido à mão. O merge segue a ordem das migrations.

| Passo | Quem | Escopo |
| --- | --- | --- |
| 0 (serial) | principal | congela as interfaces: `V2` (`banned_at`), `UserProfileDto.banned` (sempre `false` até o S7), `ProfileService.findDtos(subs)`, `ApiException` e a lista de códigos (door 7), e o `WriteGate` (AD-010, depois movido para o filtro `WriteGateFilter`) com o teste dele. `ContentPolicy` e `ModerationPolicy` nascem nas fatias que as usam. Commit antes de abrir as worktrees |
| A | agent 1 | **S1**, depois **S7** (`profile` e `moderation`) |
| A | agent 2 | **S2**, depois **S3** (`content`) |
| integração | principal | merge de A; `./gradlew build` |
| B | agent 1 | **S5** comentários |
| B | agent 2 | **S6** votos em post; **S4** feed `new` |
| integração | principal | merge de B; **S4** `top` (precisa do score do S6); **S6** votos em comentário (precisa do S5, `V8`); **S8** remoção; revisão |

O F1-S7 do ROADMAP (moderação) está dividido em dois aqui: **S7** é o banimento e **S8** é a remoção. A `ltree` e o spike previsto antes saem: com `root_id` e `depth` (door 3) a Fase 1 não precisa dela. Fica uma vaga livre de agent, e não vale ocupá-la: cada fatia restante depende de outra.

## Criteria

### S1: Trocar o apelido (P1)

O estudante escolhe o próprio apelido público, e `/me` mostra se está banido.

**Acceptance Criteria**

1. WHEN o usuário `student` faz `PATCH /api/v1/me {"nickname":"Ana_Lima"}` THEN the system SHALL responder `200 {id, nickname:"Ana_Lima", roles, banned:false}` e o `GET /me` seguinte SHALL devolver o mesmo apelido; `GET /me` SHALL incluir `banned`
2. IF o apelido não casa `^[A-Za-z0-9_]{3,30}$` ou falta THEN the system SHALL responder `400 validation_failed`
   - `ab` → 400; `abc` → 200; 30 caracteres → 200; 31 → 400; `ana lima` → 400; corpo `{}` → 400
3. IF o apelido já pertence a outro usuário, sem diferenciar maiúsculas, THEN the system SHALL responder `409 nickname_taken`
   - `ANA_LIMA` quando outro tem `ana_lima` → 409; o próprio usuário trocando `ana_lima` para `Ana_Lima` → 200

### S2: Categorias (P1)

O admin cria e edita categorias; qualquer usuário logado as lista.

**Acceptance Criteria**

4. WHEN `admin` faz `POST /api/v1/categories {name, slug, description?}` THEN the system SHALL responder `201 {id, name, slug, description}` com `id` UUID v7
   - `name` 3-60 após `trim`; `slug` `^[a-z0-9]+(-[a-z0-9]+)*$` com 3-60; `description` 0-300, ausente vira `""`; fora disso → `400 validation_failed`
5. IF `student` ou `moderator` chama `POST` ou `PATCH` em `/categories` THEN the system SHALL responder `403 forbidden`; sem token SHALL ser `401 unauthenticated`
6. IF o `name` ou o `slug` já existe, sem diferenciar maiúsculas, THEN the system SHALL responder `409 category_name_taken` ou `409 category_slug_taken`
   - `ALGEBRA` quando existe `algebra` → 409; no `PATCH`, trocar o nome para o dele mesmo → 200
7. WHEN `admin` faz `PATCH /categories/{id} {name?, description?}` THEN the system SHALL responder `200` com os campos novos e o `slug` SHALL permanecer o mesmo, mesmo que o corpo traga `slug`; categoria inexistente SHALL ser `404 category_not_found`
8. WHEN qualquer usuário logado faz `GET /categories` THEN the system SHALL responder `200` com a lista ordenada por `name` sem diferenciar maiúsculas, e `[]` quando não há nenhuma
9. WHEN alguém chama `GET /api/v1/admin/ping` THEN the system SHALL responder `404 not_found`, e `AdminController` SHALL deixar de existir

### S3: Posts (P1)

O estudante publica um post de texto numa categoria e o autor edita e apaga o seu.

**Acceptance Criteria**

10. WHEN um usuário logado faz `POST /categories/{id}/posts {title, body?}` THEN the system SHALL responder `201` com o `Post` (`status:"ACTIVE"`, `score:0`, `myVote:0`, `editedAt:null`, `author:{id, nickname}`), mesmo que ele nunca tenha chamado `/me`
11. IF `title` (após `trim`) não tem 3-150 caracteres, ou `body` passa de 10000, THEN the system SHALL responder `400 validation_failed`
    - `"  ab "` → 400; 150 caracteres → 201; 151 → 400; `body` ausente → 201 com `body:""`; `body` de 10000 → 201; de 10001 → 400
12. IF a categoria não existe THEN the system SHALL responder `404 category_not_found`
13. WHEN um usuário logado faz `GET /posts/{id}` THEN the system SHALL responder `200` com o `Post`; id inexistente SHALL ser `404 post_not_found`
14. WHEN o autor faz `PATCH /posts/{id} {title?, body?}` THEN the system SHALL responder `200` com os campos novos e `editedAt` preenchido; as regras do critério 11 valem para o que vier; corpo sem nenhum dos dois campos SHALL ser `400`
15. IF quem edita ou apaga não é o autor THEN the system SHALL responder `403 not_author`, inclusive para `moderator` e `admin`
16. WHEN o autor faz `DELETE /posts/{id}` THEN the system SHALL responder `204` e o `GET /posts/{id}` SHALL responder `200` com `status:"DELETED_BY_AUTHOR"` e `title`, `body` e `author` nulos
17. IF o post não está `ACTIVE` e alguém faz `PATCH` ou `DELETE` THEN the system SHALL responder `409 content_removed`

### S4: Feed por categoria (P1)

O estudante lê os posts de uma categoria por `new` ou `top`, página a página.

**Acceptance Criteria**

18. WHEN um usuário logado faz `GET /categories/{id}/posts` sem parâmetros THEN the system SHALL responder `200 {items, nextCursor}` com até 20 `PostSummary` do mais novo para o mais antigo; categoria sem posts SHALL devolver `items:[]` e `nextCursor:null`; categoria inexistente SHALL ser `404 category_not_found`
19. IF `limit` não está entre 1 e 50, ou `sort` não é `new`/`top`, ou `period` não é `day`/`week`/`month`/`all`, THEN the system SHALL responder `400 validation_failed`
    - `limit=0` → 400; `limit=50` → 200; `limit=51` → 400; `sort=hot` → 400
20. WHEN `nextCursor` é enviado em `cursor` THEN the system SHALL continuar a lista sem repetir nem pular itens, mesmo que entrem posts novos entre as chamadas, e a última página SHALL trazer `nextCursor:null`; cursor adulterado SHALL ser `400 invalid_cursor`
    - 45 posts, `limit=20` → páginas de 20, 20 e 5; um post criado depois da primeira página não aparece repetido na segunda
21. WHEN `sort=top` THEN the system SHALL ordenar por `score` decrescente e, em empate, pelo mais novo, e SHALL incluir só posts criados dentro de `period` (padrão `week`)
    - criado há 6 dias e 23 h → entra em `week`; há 7 dias e 1 minuto → fora de `week`, dentro de `month`; `period=all` → sempre entra; mesmo `score` → o mais novo primeiro
22. WHILE um post está `DELETED_BY_AUTHOR` ou `REMOVED_BY_MODERATOR` the system SHALL omiti-lo do feed
23. WHEN uma página de 20 posts de 20 autores diferentes é lida THEN the system SHALL resolver os apelidos com uma única consulta de perfis em lote (teste conta as consultas), e cada item SHALL trazer `myVote` do usuário que lê

### S5: Comentários em árvore (P1)

O estudante responde a um post ou a outro comentário, até 6 níveis, e lê a discussão inteira.

**Acceptance Criteria**

24. WHEN um usuário logado faz `POST /posts/{id}/comments {body, parentId?}` THEN the system SHALL responder `201` com o `Comment` (`depth:1` sem `parentId`, `depth` do pai mais 1 com `parentId`, `score:0`, `status:"ACTIVE"`)
25. IF `body` (após `trim`) não tem 1-5000 caracteres THEN the system SHALL responder `400 validation_failed`
    - vazio → 400; `"   "` → 400; 5000 → 201; 5001 → 400
26. IF `parentId` não existe ou pertence a outro post THEN the system SHALL responder `404 comment_not_found`; IF o pai está no nível 6 THEN the system SHALL responder `422 max_depth_exceeded`
    - pai no nível 5 → 201 com `depth:6`; pai no nível 6 → 422
27. IF o post ou o comentário pai não está `ACTIVE` THEN the system SHALL responder `409 content_removed`; post inexistente SHALL ser `404 post_not_found`
28. WHEN um usuário logado faz `GET /posts/{id}/comments` THEN the system SHALL responder `200 {items, nextCursor}` com até 20 comentários raiz, do mais antigo para o mais novo, cada um com a subárvore inteira em `replies`, também do mais antigo para o mais novo; post sem comentários SHALL devolver `items:[]`
    - 25 raízes, `limit=20` → 20 e 5, sem repetir nem pular; `limit` fora de 1-50 → `400 validation_failed`; cursor adulterado → `400 invalid_cursor`
29. WHILE um comentário está `DELETED_BY_AUTHOR` ou `REMOVED_BY_MODERATOR` the system SHALL mantê-lo na árvore, na mesma posição, com `body` e `author` nulos e as respostas e o `score` preservados
30. WHEN o autor faz `PATCH /comments/{id} {body}` THEN the system SHALL responder `200` com `editedAt` preenchido; `DELETE` SHALL responder `204` e passar o `status` a `DELETED_BY_AUTHOR`; quem não é o autor SHALL receber `403 not_author`; comentário que não está `ACTIVE` SHALL dar `409 content_removed`; id inexistente SHALL ser `404 comment_not_found`

### S6: Votos (P1)

O estudante vota positivo ou negativo em posts e comentários, troca e retira o voto, e o `score` não se perde.

**Acceptance Criteria**

31. WHEN um usuário logado faz `PUT /posts/{id}/vote {value:1}` ou `{value:-1}` THEN the system SHALL responder `200 {score, myVote}`; um segundo `PUT` com valor diferente SHALL trocar o voto e mover o `score` em 2; o mesmo valor de novo SHALL responder `200` sem mudar nada
    - `1` → score 1; `-1` → score -1; `-1` de novo → score -1; `DELETE` → score 0 e `myVote:0`
32. WHEN o usuário faz `DELETE /posts/{id}/vote` THEN the system SHALL responder `200 {score, myVote:0}`; sem voto prévio SHALL responder `200` sem mudar o `score`
33. IF `value` não é 1 nem -1 THEN the system SHALL responder `400 validation_failed`; post inexistente SHALL ser `404 post_not_found`; post que não está `ACTIVE` SHALL ser `409 content_removed`
34. WHEN o autor vota no próprio post ou comentário THEN the system SHALL aceitar e responder `200` (não há regra contra autovoto)
35. WHEN `GET /posts/{id}` e a listagem de comentários respondem THEN the system SHALL trazer `score` igual à soma dos votos e `myVote` do usuário que lê
36. IF várias requisições votam ao mesmo tempo THEN the system SHALL manter `score` igual à soma dos votos e no máximo uma linha por usuário e alvo
    - 20 usuários votando `1` ao mesmo tempo → score 20; o mesmo usuário enviando `1` e `-1` ao mesmo tempo → uma linha, score 1 ou -1; teste determinístico com barreira, que falha se `score = score + :delta` virar ler e gravar
37. WHEN o conteúdo é apagado ou removido THEN the system SHALL manter votos e `score` como estavam
38. WHEN o usuário faz `PUT` ou `DELETE /comments/{id}/vote` THEN the system SHALL aplicar os critérios 31 a 37 ao comentário, com `404 comment_not_found` para id inexistente

### S7: Banimento (P1)

O moderador ou admin bane e desbane um usuário; o banido lê, mas não escreve nem vota.

**Acceptance Criteria**

39. WHEN `moderator` ou `admin` faz `PUT /moderation/users/{sub}/ban {reason}` THEN the system SHALL responder `204`, o `GET /me` do banido SHALL mostrar `banned:true` e SHALL existir uma `ModerationAction` `BAN` com quem baniu, o alvo e o motivo
    - `reason` de 3 a 300 caracteres após `trim`; `ab` → `400 validation_failed`; 301 → 400
40. IF quem chama não tem papel `MODERATOR` nem `ADMIN` THEN the system SHALL responder `403 forbidden`; IF o `sub` é o do próprio chamador THEN `422 cannot_ban_self`; IF o `sub` não tem perfil THEN `404 user_not_found`
41. IF o usuário já está banido THEN the system SHALL responder `204` sem criar outra `ModerationAction`
42. WHEN `DELETE /moderation/users/{sub}/ban` THEN the system SHALL responder `204`, `banned:false` e uma `ModerationAction` `UNBAN`; usuário não banido SHALL dar `204` sem ação nova
43. WHILE um usuário está banido the system SHALL responder `403 user_banned` em toda rota de escrita (`PATCH /me`, criar, editar e apagar post e comentário, `PUT` e `DELETE` de voto, criar e editar categoria, ban, desbanimento e remoção), antes de qualquer outra checagem, e SHALL continuar respondendo as leituras
    - o `WriteGateFilter` cobre toda rota não `GET` de `/api/v1/**`, inclusive as futuras; o S7 acrescenta um teste que enumera os mapeamentos não `GET` e falha se algum, chamado por um banido que só tem `STUDENT`, não responder `403 user_banned`
44. WHEN o moderador desbane o usuário THEN the system SHALL voltar a aceitar as escritas dele na requisição seguinte

### S8: Remoção por moderação (P1)

O moderador ou admin remove um post ou comentário de qualquer autor e deixa o motivo registrado.

**Acceptance Criteria**

45. WHEN `moderator` ou `admin` faz `POST /moderation/posts/{id}/removal {reason}` THEN the system SHALL responder `204`, o post SHALL passar a `REMOVED_BY_MODERATOR` (placeholder no `GET`, fora do feed) e SHALL existir uma `ModerationAction` com o motivo
    - `reason` de 3 a 300 caracteres após `trim`, senão `400 validation_failed`
46. WHEN o mesmo é feito em `POST /moderation/comments/{id}/removal` THEN the system SHALL manter o comentário na árvore como placeholder, com respostas, votos e `score` preservados
47. IF quem chama não é `MODERATOR` nem `ADMIN` THEN the system SHALL responder `403 forbidden`; IF o alvo não existe THEN `404 post_not_found` ou `404 comment_not_found`; IF o alvo já não está `ACTIVE` THEN `409 content_removed`
48. The system SHALL nunca devolver o motivo de uma remoção ou de um banimento em nenhuma resposta da API
    - `GET` de post, feed, comentários e `/me` do autor removido ou banido não contêm o texto do motivo
49. The system SHALL documentar toda rota e todo `code` novo em `openapi.json` (o `OpenApiContractTest` falha se estiver desatualizado), e `ModularityTest` SHALL passar com `profile`, `content` e `moderation`, sem que `moderation` ou `content` importem `profile.internal`

## Out of scope

| Excluded | Why |
| --- | --- |
| Contagem de comentários nos itens do feed | exige contador consistente com remoções; entra com o `hot` (Fase 3) |
| Feed geral (todas as categorias) e prévia do corpo no feed | o ROADMAP pede feed por categoria; o feed devolve só o título |
| Ordenar comentários por voto | ficou cronológico (decisão do usuário); o `hot` vem na Fase 3 |
| Histórico de edições | só `editedAt` |
| Mover post de categoria, apagar ou arquivar categoria, vínculo com curso | a Fase 2 decide se o curso vem de claim ou de tabela |
| Lista de usuários banidos e consulta ao motivo | sem tela de moderação até a Fase 4; o motivo fica no `moderation_action` |
| Banimento com prazo | decisão do usuário: permanente até o desbanimento |
| Denúncias, fila, janela de edição, busca | Fase 2 |
| Rate limit, notificações, LGPD, imagens e anexos (RustFS) | Fase 3 |
| Validar o papel do alvo do ban | a API só vê o papel de quem chama; o papel do alvo mora no Keycloak |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Profundidade máxima de comentários | 6 níveis; responder no nível 6 dá `422 max_depth_exceeded` | user: "6 níveis (Recomendado)" | y |
| Autovoto | permitido, sem regra | user: "Sim" | y |
| Conteúdo apagado ou removido | fica na árvore com `status` `DELETED_BY_AUTHOR` ou `REMOVED_BY_MODERATOR`, sem título, corpo nem autor; respostas e votos ficam | user: "Fica na árvore, com motivo (Recomendado)" | y |
| Banimento | permanente até o desbanimento, bloqueio total de escrita, motivo obrigatório visível só à moderação | user: "Permanente, bloqueio total de escrita (Recomendado)" | y |
| Janelas do `top` | `day`, `week`, `month`, `all`; padrão `week` | user: "dia/semana/mês/sempre, padrão semana (Recomendado)" | y |
| Comentários | raízes por cursor, antigos primeiro, subárvore inteira | user: "Raízes por cursor, antigos primeiro (Recomendado)" | y |
| Limites de texto | título 3-150, corpo 0-10000, comentário 1-5000, após `trim` | user: "Título 3-150, corpo 0-10000, comentário 1-5000 (Recomendado)" | y |
| Categoria | nome, slug e descrição; sem curso nem exclusão | user: "Nome, slug, descrição; sem curso nem exclusão (Recomendado)" | y |
| Motivo da remoção | obrigatório, 3-300, só para a moderação | user: "Sim, texto 3-300, só para a moderação (Recomendado)" | y |
| Quem bane | `MODERATOR` e `ADMIN`, sem banir a si mesmo | user: "Moderador e admin, sem banir a si mesmo (Recomendado)" | y |
| Responder ou votar em conteúdo removido | bloqueado com `409 content_removed` | user: "Bloqueia: 409 `content_removed` (Recomendado)" | y |
| Post removido no feed | some do feed; `GET /posts/{id}` devolve o placeholder | user: "Some do feed, GET direto mostra placeholder (Recomendado)" | y |
| Autor público | `{id, nickname}` com `id` = `sub` | user: "`{id, nickname}`, com id = sub do Keycloak (Recomendado)" | y |
| Regra do apelido no `PATCH /me` | `^[A-Za-z0-9_]{3,30}$`, único sem diferenciar maiúsculas (como o índice atual); sem limite de trocas | o índice `user_profile_nickname_lower_uk` já define a unicidade | n |
| Tamanho de página | padrão 20, máximo 50 | valor comum e fácil de mudar | n |
| `slug` da categoria | imutável depois de criado | evita quebrar links; o `PATCH` ignora o campo | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source (os documentos não desenham telas; os dois pontos em que a Fase 1 detalha o ROADMAP estão nas Assumptions).

## Sources

- `ROADMAP.md` (Fase 1, F1-S1 a F1-S7) - binding - escopo e "Pronto quando"
- `.specs/features/phase-1-mvp/request.md` - binding - pedido e proposta de ondas
- `.specs/STATE.md` AD-003, AD-005, AD-006, AD-008, AD-009 - binding - RBAC e ABAC, ids UUID v7 e erros, estado do perfil, módulos, DTOs
- `reports/Arquitetura modular Spring Boot Kotlin.md` - informational - comparação de árvore (`ltree`, lista de adjacência), votos e `score`
