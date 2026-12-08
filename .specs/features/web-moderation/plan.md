# Web moderation

**Approved**: 2026-12-08 - user: "Ok"
**Settled mid-build:** none
**Review:** sent at 6737c15
**Fix pass:** done - the API now exposes `Retry-After` to browsers (CorsConfig, CorsTest, AD-080), so the 429 sentences of the queue, the resolution and the direct removal carry the seconds; tests added for criteria 16 and 18 (one form open). Not changed: criterion 22 (a case another moderator already resolved is only marked stale, so its card keeps the sentence until the tab is changed) is left as built and put to the user, since refreshing at once would remove the card with its message; criterion 33 is covered by the existing ReportQueueServiceTest case of a removed post that stays OPEN; the curly quotes and the "Ver" of the Resolvidas capture follow the plan, not the sample data.

## Problem

O cliente web não tem como um moderador agir. `/moderation` abre a página "Em construção" (só `MODERATOR` e `ADMIN` entram nela), e nada no Perfil leva até ela. A API já tem a fila de denúncias (`GET /moderation/reports`), a resolução (`POST /moderation/reports/{id}/resolution`) e a remoção direta de post e comentário, mas só `curl` as usa. Um moderador que recebe uma denúncia não a vê, não a dispensa e não remove o conteúdo; ao ler um post ou comentário ofensivo que ninguém denunciou, não tem como removê-lo. Uma denúncia de comentário também não diz a que post o comentário pertence, então nem "Ver" seria possível.

Quando isto for entregue, um moderador abre "Fila de moderação" no Perfil, vê as denúncias abertas, as mais denunciadas primeiro, abre o conteúdo, dispensa a denúncia ou remove o conteúdo informando o motivo, e consulta as resolvidas; ao ler um post ou comentário alheio, remove-o pelo menu "Mais opções".

## Shape

Isto reaproveita `RoleGuard` e `/moderation` (já guardada), o hook gerado `listReportCases` e `resolveReportCase`, `removePost` e `removeComment`, `QueryState`, `useNearEnd`, `relativeTime`, `ConfirmDialog`, `OptionsMenu`, os rótulos de motivo de `features/reports` e o padrão de rolagem infinita e de 429 da busca (AD-078); acrescenta a feature `features/moderation` com a fila, o formulário de motivo e as regras puras. As regras que mudam um resultado (que estado um caso mostra, se o motivo vale, qual mensagem um 409 ou 429 ganha, quem vê "Remover") ficam em módulos puros de `features/moderation`, testados com Vitest sem navegador; a regra do `postId` roda no `moderation` do API, testada pelos testes de integração dele.

1. moderador abre "Fila de moderação" no `Profile` (exists) -> `/moderation` (exists) - `RoleGuard` (exists) deixa entrar só `MODERATOR` e `ADMIN`
2. `Moderation page` (new) -> `queueRules` (new) - decide o selo, o texto e as ações de cada caso a partir de `targetStatus`, `status`, `resolution`
3. `Moderation page` -> `useReportQueue` (new) -> `listReportCases` (exists) - uma página por vez por `nextCursor`, `status` `OPEN` ou `RESOLVED` conforme a aba
4. `listReportCases` -> `ReportQueueService` (exists, door 1) - devolve cada caso com `postId`
5. "Ver" -> `/posts/:postId` (exists)
6. "Dispensar" ou "Remover e resolver" -> `useResolveCase` (new) -> `resolveReportCase` (exists) - `DISMISSED`, ou `ACTIONED` com `reason`; ao dar certo, invalida as duas listas
7. "Remover (moderação)" no menu do post ou comentário -> `ModeratorMenu` (new) -> `removePost` / `removeComment` (exists) - com `reason`; ao dar certo, invalida o post e os comentários

```mermaid
sequenceDiagram
    participant M as Moderador
    participant F as Profile
    participant G as RoleGuard
    participant P as Moderation page
    participant R as queueRules
    participant H as useReportQueue
    participant A as listReportCases API
    participant S as ReportQueueService
    participant X as useResolveCase
    participant V as resolveReportCase API
    participant U as ModeratorMenu
    participant D as removePost / removeComment API
    M->>F: 1. abre Fila de moderação
    F->>G: 1. /moderation
    G->>P: 1. só MODERATOR e ADMIN
    P->>H: 3. status da aba
    H->>A: GET /api/v1/moderation/reports
    A->>S: 4. lista casos
    S-->>H: items com postId, nextCursor
    H-->>P: páginas
    P->>R: 2. estado de cada caso
    M->>P: 5. Ver abre /posts/:postId
    M->>X: 6. Dispensar / Remover e resolver
    X->>V: POST resolution
    V-->>X: 204 ou 409
    M->>U: 7. Remover (moderação)
    U->>D: POST removal com reason
    D-->>U: 204 ou 409
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `ReportCaseResponse` ganha `postId`; ninguém além do cliente web lê esse DTO |
| stored data | nothing to migrate (`postId` vem de `post.id` do alvo ou de `comment.post_id` na leitura) |
| readers | a fila `/moderation`, "Ver", e o item "Remover (moderação)" do menu do post e do comentário |

```mermaid
erDiagram
    ReportCase ||--o{ Report : "agrupa"
    ReportCase }o--|| Post : "alvo POST"
    ReportCase }o--|| Comment : "alvo COMMENT"
    Comment }o--|| Post : "pertence a"
    ModerationAction }o--|| Post : "remoção"
    ModerationAction }o--|| Comment : "remoção"
```

New: nothing - read only (a coluna `post_id` do comentário já existe). One-way constraints: `postId` obrigatório e nunca nulo em `ReportCaseResponse` (door 1).

```mermaid
stateDiagram-v2
    [*] --> OPEN : primeira denúncia
    OPEN --> RESOLVED_DISMISSED : Dispensar
    OPEN --> RESOLVED_ACTIONED : Remover e resolver
    RESOLVED_DISMISSED --> [*]
    RESOLVED_ACTIONED --> [*]
```

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /api/v1/moderation/reports` (muda: o item ganha `postId`) | `status?`, `cursor?`, `limit?` | `items[]` com `postId` (uuid, nunca nulo), `nextCursor` | 200, 400, 401, 403 `forbidden` ou `user_banned`, 429 | `MODERATOR`, `ADMIN`; os demais 403 |

As outras rotas de moderação não mudam.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. `postId` em `ReportCaseResponse` | `val postId: UUID` — o post de um caso `POST` é o próprio `targetId`; o de um caso `COMMENT` é o `post_id` do comentário | `postId` nulo em caso de post: obriga o cliente a ramificar por `targetType` em todo uso. Buscar o comentário pelo front: não existe rota que devolva um comentário sozinho |

- Nothing else in this change is hard to reverse

## Criteria

### S1: Abrir a fila de denúncias e ir ao conteúdo (P1)

Um moderador chega à fila pelo Perfil, vê as denúncias abertas e abre o conteúdo; a API devolve `postId`.

**Acceptance Criteria**

1. The `GET /api/v1/moderation/reports` response SHALL carry `postId` on every item, in `OPEN` and in `RESOLVED`
   - caso de post → `postId` = `targetId`; caso de comentário → `postId` = o post do comentário; comentário já removido pela moderação → `postId` continua preenchido
2. WHEN a user with `MODERATOR` or `ADMIN` opens the Perfil THEN the system SHALL show a link "Fila de moderação" to `/moderation`, with no badge or count
   - STUDENT → o link não aparece
3. WHEN a moderator opens "Fila de moderação" THEN the system SHALL show the screen in `.specs/features/web-moderation/captures/moderacao-abertas-light.png` and `.specs/features/web-moderation/captures/moderacao-abertas-dark.png` (`.specs/features/web-moderation/captures/moderacao.dc.html`), with the tab "Abertas" selected and the cases in the order the API answers (mais denunciados primeiro)
4. The system SHALL show, in each open case, the band "Post · N denúncia(s)" or "Comentário · N denúncia(s)", the `preview`, a chip "<motivo> ×n" per reason in `reasons` and "última denúncia há <tempo>" from `lastReportedAt`
   - `reasons` {OFFENSIVE: 2, SPAM: 1} → "Ofensivo ×2", "Spam ×1"; `OFF_TOPIC` → "Fora do assunto"; `OTHER` → "Outro"
5. WHEN the moderator uses "Ver" in a case THEN the system SHALL open `/posts/<postId>` of that case
   - caso de comentário → abre o post do comentário
6. WHILE a case is open and its `targetStatus` is `ACTIVE` the system SHALL show "Ver", "Dispensar" and "Remover conteúdo"
7. WHILE a case is open and its `targetStatus` is `DELETED_BY_AUTHOR` or `REMOVED_BY_MODERATOR` the system SHALL show the badge "já removido" and only "Ver" and "Dispensar", and, in place of the null `preview`, the sentence "Conteúdo apagado pelo autor." or "Conteúdo removido pela moderação."
8. WHEN a user without `MODERATOR` or `ADMIN` opens `/moderation` THEN the system SHALL keep showing the 403 page of web-foundation (already built)

### S2: Resolvidas, rolagem e falha (P1)

Todos os estados da fila: aba Resolvidas, vazio, carregando, erro, rolagem e limite.

**Acceptance Criteria**

9. WHEN the moderator picks the tab "Resolvidas" THEN the system SHALL show the screen in `.specs/features/web-moderation/captures/moderacao-resolvidas.png`, asking the API for `status=RESOLVED`, with each case carrying the badge "conteúdo removido" for `ACTIONED` or "dispensada" for `DISMISSED` and "resolvida há <tempo>" from `resolvedAt`, and no action buttons except "Ver"
10. IF the open list has no case THEN the system SHALL show "Fila vazia" and "Nenhuma denúncia aberta. Bom trabalho." as in `.specs/features/web-moderation/captures/moderacao-fila-vazia.png`
11. IF the resolved list has no case THEN the system SHALL show "Nada resolvido ainda" and "As denúncias resolvidas aparecem aqui."
12. The system SHALL show the sentence "Ordem: mais denunciados primeiro nas abertas; resolvidos mais recentes primeiro." under the list
13. WHILE a page is loading THEN the system SHALL show the loading state of `QueryState`; IF the request fails THEN it SHALL show the error state of `QueryState` with its retry
14. WHEN the moderator scrolls near the end of the list and `nextCursor` is not null THEN the system SHALL ask the next page with that cursor and add its cases after the loaded ones, with no button "Carregar mais"
    - página com `nextCursor` nulo → não pede mais
15. IF the API answers 429 THEN the system SHALL keep the cases already loaded and show "Muitas consultas. Tente de novo em N segundos.", with N from the header `Retry-After`
    - `Retry-After: 30` → "Tente de novo em 30 segundos."
16. WHEN the moderator changes the tab THEN the system SHALL close any open reason form and show that tab's list

### S3: Dispensar e remover pela fila (P1)

O moderador resolve um caso aberto.

**Acceptance Criteria**

17. WHEN the moderator uses "Dispensar" in an open case THEN the system SHALL call `resolveReportCase` with `outcome` `DISMISSED` and no confirmation, and on 204 the case SHALL leave "Abertas" and appear first in "Resolvidas" with "dispensada"
18. WHEN the moderator uses "Remover conteúdo" in an open case THEN the system SHALL open, inside that card, the form in `.specs/features/web-moderation/captures/moderacao-motivo-erro.png`: label "Motivo da remoção", a text field with the placeholder "3 a 300 caracteres. Fica no registro da moderação.", "Cancelar" and "Remover e resolver"; only one card has the form open
19. IF the moderator uses "Remover e resolver" with a reason that, trimmed, has fewer than 3 or more than 300 characters THEN the system SHALL show "Informe um motivo com 3 a 300 caracteres." and send nothing
    - "ab" → mensagem; "abc" → envia; 300 caracteres → envia; 301 → mensagem; só espaços → mensagem
20. WHEN the moderator uses "Remover e resolver" with a valid reason THEN the system SHALL call `resolveReportCase` with `outcome` `ACTIONED` and that `reason` (trimmed), and on 204 the case SHALL leave "Abertas" and appear first in "Resolvidas" with "conteúdo removido"
21. WHILE a resolution is being sent the system SHALL disable the buttons of that card, so it is sent once
22. IF the API answers 409 `report_already_resolved` THEN the system SHALL show "Outra pessoa da moderação já resolveu esta denúncia." in the card and refresh both lists
23. IF the API answers 409 `content_removed` on "Remover e resolver" THEN the system SHALL show "O conteúdo já foi removido. Dispense a denúncia." in the card, refresh the list, and the case SHALL then show "já removido" with no "Remover conteúdo"
24. IF the API answers 404 `report_not_found`, 403 or any other failure THEN the system SHALL show the `detail` of the problem in the card and keep the form and the typed reason
25. IF the API answers 429 on a resolution THEN the system SHALL show "Muitas ações em pouco tempo. Tente de novo em N segundos." in the card, N from `Retry-After`

### S4: Remover pelo post ou comentário (P2)

O moderador remove um conteúdo alheio ativo sem passar pela fila.

**Acceptance Criteria**

26. WHERE the viewer is `MODERATOR` or `ADMIN` (roles from `getMe`) and a post is `ACTIVE` and not the viewer's, the page of the post SHALL show the "Mais opções do post" menu with the single item "Remover (moderação)"
    - post do próprio moderador → o menu é o do dono ("Editar", "Apagar"); STUDENT em post alheio → sem menu
27. WHERE the viewer is `MODERATOR` or `ADMIN` and a comment is `ACTIVE` and not the viewer's, the comment SHALL show the "Mais opções do comentário" menu with the single item "Remover (moderação)"
28. WHEN the moderator picks "Remover (moderação)" THEN the system SHALL open a dialog titled "Remover este post?" or "Remover este comentário?" with the field "Motivo da remoção" (same placeholder and rule as criterion 19), "Cancelar" and "Remover"
29. WHEN the moderator confirms with a valid reason THEN the system SHALL call `removePost` or `removeComment` with the trimmed reason, and on 204 close the dialog and show the post or comment as removed by the moderation, as the page already shows one
30. IF the reason is not valid THEN the system SHALL show "Informe um motivo com 3 a 300 caracteres." and send nothing
31. IF the API answers 409 `content_removed` THEN the system SHALL show "O conteúdo já foi removido." in the dialog and refresh the post or comments
32. IF the API answers 403, 404 or 429 THEN the system SHALL show the `detail` of the problem (429: "Muitas ações em pouco tempo. Tente de novo em N segundos.") in the dialog and keep the typed reason
33. WHEN a moderator removes content that has an open case THEN the case SHALL stay `OPEN` and the queue SHALL show it with "já removido" (criterion 7)

### Screens and widths

34. The system SHALL show the queue at 390 px as in the captures (header with back arrow "Voltar ao perfil", title "Moderação" and theme toggle) and from 1024 px inside the desktop shell as the other screens do (AD-068, AD-069), in light and dark theme
35. The system SHALL give every control of the queue a name a screen reader reads ("Ver", "Dispensar", "Remover conteúdo", the tabs with `aria-pressed`) and the error and the empty messages `role="alert"` or `role="status"`

## Out of scope

| Excluded | Why |
| --- | --- |
| Banir e desbanir (`PUT/DELETE /moderation/users/{sub}/ban`) | o usuário limitou o escopo à fila e à remoção direta; nenhuma tela do protótipo o desenha |
| Anexos do post na fila (`listPostAttachmentsForModeration`) | AD-079 (2); o moderador os vê no post por "Ver" |
| Total de casos abertos (selo e "Abertas (N)") | AD-079 (1); a API não tem total |
| Resolver o caso aberto quando o moderador remove direto | o usuário escolheu "o caso fica na fila"; a API não muda |
| Atalho "Administração" e a edição do perfil | pertencem ao plano do Perfil e da Administração |
| Casos com alvo `USER` | nenhuma rota cria denúncia de usuário; a fila só mostra post e comentário |
| Notificar o autor da remoção | a API não tem esse evento |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Cor da faixa do card | uma cor do tema por tipo (post e comentário), sem tomar as cinco cores do protótipo, que são dados de exemplo | a faixa é decoração; as cores existem como tokens | n |
| Dados de exemplo do protótipo (cinco casos) | não são entregues; a fila lê a API | o app roda contra a API real | n |
| "Dispensar" sem confirmação | resolve na hora, como o protótipo | o protótipo não desenha confirmação e o caso fica em "Resolvidas" | n |
| Um caso resolvido sai de "Abertas" e entra no topo de "Resolvidas" | as duas listas são invalidadas e relidas | a API ordena "Resolvidas" por `resolvedAt` decrescente | n |
| "Ver" abre o post sem rolar até o comentário | só `/posts/:postId` | a página do post não tem âncora de comentário | n |
| Cabeçalho próprio no celular | seta "Voltar ao perfil", título e tema, sem barra inferior; a partir de 1024 px o shell fica (como `Post`, `Novo`, `Busca`, `handle.ownChrome`) | AD-077 (7) | n |
| Item único no menu do moderador | só "Remover (moderação)"; o dono continua com "Editar" e "Apagar" | o moderador não edita nem apaga texto alheio | n |
| O texto "Conteúdo apagado pelo autor." / "Conteúdo removido pela moderação." | as frases do critério 7 | o protótipo mostra o preview, que a API devolve nulo nesse estado | n |
| Moderador que também é autor | vê o menu do dono, nunca o de moderação | a remoção do próprio conteúdo é "Apagar" | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| "Abertas (3)" na aba e selo "3 abertas" no atalho do Perfil | "Abertas" e atalho sem selo | y - AD-079 (1) |
| "1 anexo (visível só para a moderação)" no card de post | a linha não aparece | y - AD-079 (2) |
| "Ver" abre `Post.dc.html` | "Ver" abre `/posts/:postId`, com `postId` novo na API | y - AD-079 (3) |
| a lista termina nos cinco casos de exemplo | rolagem infinita e 429 mantém o carregado | y - AD-079 (4) |
| remoção só pela fila | também "Remover (moderação)" no menu do post e do comentário | y - AD-079 (5) |

## Sources

- Protótipo "Fórum universitário — protótipo de design", artboard `Moderacao` e atalhos de `Perfil`, lido em 2026-12-08 (versão `1796729642-8bb3`) - binding - a fila, suas abas, estados e o formulário de motivo
- ![Abertas, claro](captures/moderacao-abertas-light.png) - binding - a fila de abertas
- ![Abertas, escuro](captures/moderacao-abertas-dark.png) - binding - a fila no tema escuro
- ![Motivo com erro](captures/moderacao-motivo-erro.png) - binding - o formulário de remoção e a mensagem de erro
- ![Resolvidas](captures/moderacao-resolvidas.png) - binding - a aba Resolvidas
- ![Fila vazia](captures/moderacao-fila-vazia.png) - binding - o estado vazio de Abertas
- `captures/moderacao.dc.html` - binding - estrutura do artboard; `render.mjs` gera os PNGs (390x844, escala 2)
- `.specs/features/web-moderation/request.md` - binding - o pedido e as respostas
