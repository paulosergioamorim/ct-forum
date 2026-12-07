# Web feed and post

**Approved**: 2026-12-07 - user: "1, 2, 4" (answering the proposed order: 1 approve the plan, 2 S1 in series, 4 then S3+S6 and S4+S5 in parallel by worktree subagents)
**Settled mid-build:** order of work: S1 in series, S2 after it (not in parallel), then S3 with S6 and S4 with S5 as pairs of worktree subagents merged in plan order (user: "1, 2, 4")
**Review:** sent at 2875d13
**Fix pass:** done - F1 (a root the next page brings back is shown once: `uniqueById`) and F6 (singular "1 comentário" on the card link). F5 stays: the 200 ms delay of "Carregando…" (commit 2875d13) is kept; the text is in the DOM from the first frame. Then, at the user's request ("Pode corrigir F2, F3"): F2 (the composer is pinned at the bottom, `sticky`) and F3 (on a phone the Post draws its own top bar with back, title, theme and menu, and the shell hides its header and tab bar through `handle: { ownChrome: true }`; from `lg` the shell is unchanged), checked in the browser at 390 and 1280 px. Not changed, waiting for the user: F4 (Playwright validation by a fresh subagent); F7 is cosmetic and stays

## Problem

The web client has a shell and a login but no content: `/` and `/posts/:postId` are placeholders that say "Em construção". A student who logs in cannot see a post, vote, comment or report, and the roadmap's goal for Fase 4 ("um estudante se cadastra, loga, posta, comenta e vota pela SPA") has no screen under it. The API has the rules but not the whole shape the prototype draws: the only list is per category (`GET /categories/{categoryId}/posts`), and a `PostSummary` carries no comment count, attachment count or preview, so the "Todas" chip, the comment counter, the "1 anexo" mark and the body preview of the prototype's Feed cannot be built from it. The request gives no incident or measurement; the evidence is the placeholder pages and `openapi.json`.

When this ships, a student opens the SPA, sees the posts of every category (or one chosen category) as new, top or hot, scrolls to load more, opens a post, reads its comment tree, votes on posts and comments, writes comments and replies, reports content, and edits or deletes what they wrote.

## Shape

Reuses the generated client (`useListPosts`, `useGetPost`, `useListComments`, `useVotePost`, ... by `operationId`), the `Markdown` component, `AppShell`, `QueryState` and `ProblemScreen` of `web-foundation`, and the API's own `PostServiceImpl.feed` (the new route is that code without the category filter). Rules that change an outcome run in layers the tests reach: in the API, `PostServiceImpl` (what the global list returns, in which order, with which counts), tested by `PostServiceTest` and `PostControllerTest` over Testcontainers (AD-046); in the web client, plain modules under `src/lib` (`feedParams`, `relativeTime`, `commentTree`, `voteAction`, `reportForm`, `editRules`) that Vitest reaches without a browser, which the components only call.

1. browser opens `/` -> `FeedPage` (new) - reads `?cat=&sort=` with nuqs, calls `listCategories` for the chips and `listPosts` for the list
2. `PostController.list` (door 1, new route in exists) -> `PostServiceImpl.feed` (exists) - same ordering and cursors as the category feed, `categoryId` optional; one extra batch for comment counts and one for attachment counts
3. `FeedPage` (new) - when the last card nears the viewport it asks the next page with `nextCursor` (a ref callback with `IntersectionObserver`, no `useEffect`)
4. a click on a card -> `PostPage` (new) at `/posts/:postId` - `getPost`, then `listComments` page by page, rendered with `Markdown` (exists)
5. a vote -> `voteAction` (new, `src/lib`) decides `PUT` or `DELETE` on `/vote`; the answer's `score` and `myVote` replace the cached ones
6. the composer, "Responder", the report sheet and the author's menu -> `CommentController`, `PostController` (exists) through `createComment`, `reportPost`/`reportComment`, `updatePost`/`updateComment` and `deletePost`/`deleteComment`; each refusal code is mapped to the sentence of the screen

```mermaid
sequenceDiagram
    participant F as FeedPage
    participant C as PostController
    participant S as PostServiceImpl
    participant P as PostPage
    participant M as Markdown
    F->>C: 1-2. GET /posts?sort&categoryId&cursor
    C->>S: feed(categoryId?, sort, period, cursor)
    S-->>F: FeedPage with commentCount, attachmentCount, preview
    F->>F: 3. last card visible, next cursor
    F->>P: 4. open /posts/:postId
    P->>C: getPost, listComments
    P->>M: 4. body of the post and of each comment
    P->>C: 5-6. vote, comment, report, edit, delete
    C-->>P: score and myVote, or the refusal code
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `PostSummary` meant "title, author, score, state"; it now also says how many comments and attachments the post has and a plain-text preview. Who reads it today: the generated client (no screen yet), `OpenApiContractTest` and the feed tests |
| stored data | nothing to migrate: counts are read with one grouped statement per page, not stored |
| readers | `FeedPage` and `PostPage`; the search screen (a later plan) will reuse the card |

```mermaid
erDiagram
    Category ||--o{ Post : holds
    Post ||--o{ Comment : has
    Post ||--o{ Attachment : carries
    Post ||--o{ PostVote : receives
    Comment ||--o{ CommentVote : receives
```

New: nothing - read only (the contract of `listPosts` and three fields of `PostSummary` are door 1). One-way constraints: `commentCount`, `attachmentCount` and `preview` required in `PostSummary` (door 1).

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /api/v1/posts` | `sort` (`new`, `top` or `hot`; default `new`), `period` (default `week`), `categoryId` (optional), `cursor`, `limit` (1-50, default 20) | `FeedPage`: `items[]` of `PostSummary` (now with `commentCount`, `attachmentCount`, `preview`), `nextCursor` | `200`, `400` (`validation_failed`, `invalid_cursor`), `404` (`category_not_found` when `categoryId` names none), `401` without a token | any logged-in user; no token gets 401 |
| `GET /api/v1/categories/{categoryId}/posts` | as today | `PostSummary` gains the same three fields | `200`, `400`, `404`, `401` as today | as today |
| `GET /api/v1/posts/{id}` | as today | `PostResponse` gains `commentCount` (comments in any state; required), for the heading "N comentários" | `200`, `404`, `401` as today | as today |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. The feed contract (AD-072) | `GET /api/v1/posts?sort=top&period=week&categoryId=<uuid>&cursor=...&limit=20`, `operationId: listPosts`, tag `posts`; `PostSummary.commentCount: int`, `attachmentCount: int`, `preview: string`, all `required` | one `GET /posts` that replaces `/categories/{id}/posts`: it would break the consumed route and its tests; a stored `comment_count` column: a backfill and a second writer of the number, where one grouped statement per page already answers |

- Added while building S2: `PostResponse.commentCount: int`, required, so the Post's heading does not depend on how many pages of comments are loaded (AD-072); the alternative, counting the loaded comments, is wrong while `nextCursor` is not null
- Nothing else in this change is hard to reverse: the screens, the `src/lib` modules and the URL parameters `cat` and `sort` can be renamed in a diff.

## Criteria

### S1: the feed lists posts, from every category or one (P1)

A student opens `/` and sees posts as cards, newest first, filtered by the category chips.

**Acceptance Criteria**

1. WHEN a user calls `GET /api/v1/posts` without `categoryId` THEN the API SHALL answer 200 with the `ACTIVE` posts of every category, in the order of `sort`, with the cursors of AD-020 and AD-045
   - posts in two categories, `sort=new` → both, newest first; a post deleted by its author or removed by a moderator → absent; `limit=51` → 400 `validation_failed`
2. WHEN a user calls `GET /api/v1/posts?categoryId=<id>` THEN the API SHALL answer exactly what `GET /categories/{id}/posts` answers for that category and the same query
   - an unknown `categoryId` → 404 `category_not_found`; a malformed cursor → 400 `invalid_cursor`
3. The API SHALL send in each `PostSummary`: `commentCount`, the number of comments of the post in any state; `attachmentCount`, its attachments; `preview`, the first 200 characters of the body as plain text without the title, `""` for a post with no body
   - 3 comments of which 1 removed by a moderator → 3; a post with 2 attachments → 2; a body of 300 characters with `**bold**` → 200 characters without the asterisks; a page of 20 posts → no more than 4 statements for the counts, authors and votes together
4. WHEN a user opens `/` THEN the system SHALL show the Feed in `.specs/features/web-feed-post/captures/main-light.png` (`.specs/features/web-feed-post/captures/main.dc.html`), in dark mode as in `.specs/features/web-feed-post/captures/main-dark.png`, with "Todas" and one chip per category of `listCategories`, the tabs "Novos", "Top" and "Em alta", and each card with the author's `@nickname` and `há N min` / `há N h` / `há N dias`, the category name of its `categoryId`, title, preview, score, the comment count and, when `attachmentCount` > 0, "1 anexo" (`N anexos` for more)
   - age 0 min → "agora"; 59 min → "há 59 min"; 60 min → "há 1 h"; 23 h → "há 23 h"; 1 day → "há 1 dia"; 3 days → "há 3 dias"
5. WHEN a user uses a category chip or a tab THEN the system SHALL mark it `aria-pressed`, write `?cat=<slug>` and `?sort=<new|top|hot>` in the URL (nothing for "Todas" or "Novos"), and load the list for that choice; opening the URL with them selects them
   - `?cat=unknown` → "Todas" selected, no error; "Top" → request with `sort=top` and no `period`, so the API default `week` applies (AD-071)
6. WHEN a user scrolls until the last card is within one screen of the viewport and `nextCursor` is not null THEN the system SHALL request the next page once and append it; WHILE it loads it SHALL show "Carregando…" after the last card
   - two fast scrolls on the same cursor → one request; `nextCursor` null → no request and no "Carregando…"
7. WHEN the list has no post THEN the system SHALL show "Nada por aqui.<br>Comece a conversa." as the Feed draws it; WHILE the first page loads it SHALL show "Carregando…"; IF the request fails THEN it SHALL show the error and a "Tentar novamente" button that repeats it (`QueryState`)
8. WHEN a user clicks a card's title or preview, or its comment button THEN the system SHALL open `/posts/<id>`

### S2: the Post screen shows the post and its comment tree (P1)

**Acceptance Criteria**

9. WHEN a user opens `/posts/<id>` THEN the system SHALL show the Post in `.specs/features/web-feed-post/captures/post-light.png` (`.specs/features/web-feed-post/captures/post.dc.html`), in dark mode as in `.specs/features/web-feed-post/captures/post-dark.png`: the header "Post" with the back arrow (to the feed, keeping `?cat=&sort=`), the author, `há N min · editado` only when `editedAt` is not null, the category, title and body rendered by `Markdown`, the score, and "N comentários" with "antigos primeiro"
10. IF the post is `DELETED_BY_AUTHOR` or `REMOVED_BY_MODERATOR` THEN the system SHALL show "[apagado pelo autor]" or "[removido pela moderação]" in place of title and body and no vote or report control; IF `GET /posts/<id>` answers 404 THEN it SHALL show the 404 page of `web-foundation`
11. WHEN the page opens THEN the system SHALL list the comments by `listComments` as a tree, roots oldest first with their replies under them, indented 16 px per level up to level 2 (deeper levels keep the level-2 indent), with the left bar colours of the Post capture; WHEN `nextCursor` is not null it SHALL load the next roots as in criterion 6
    - depth 1, 2, 3, 4 → indent 0, 16, 32, 32 px; 6 roots with `limit=20` → no second request
12. The system SHALL mark a comment "autor" when its author is the post's author and "você" when it is the viewer's (`getMe`), and show an erased account's content under `@usuário removido`
13. IF a comment is `REMOVED_BY_MODERATOR` THEN the system SHALL show "[removido pela moderação]" struck through as the Post capture draws it, and IF `DELETED_BY_AUTHOR` "[apagado pelo autor]" in the same style, with no vote, reply or report control on either; their replies stay visible
14. WHEN the post has no comments THEN the system SHALL show "Sem comentários ainda. Seja o primeiro." under the heading "0 comentários"
15. WHEN a post is open THEN the system SHALL show the attachments of `PostResponse` as links with the file name and size, opened in a new tab, and SHALL NOT show an image, video or preview of them (AD-039)

### S3: votes (P1)

**Acceptance Criteria**

16. WHEN a user uses "Voto positivo" or "Voto negativo" on a post (Feed card or Post) or comment, with `myVote` 0 or the other value THEN the system SHALL send `PUT .../vote` with `{value: 1}` or `{value: -1}`, and WHEN it equals the current `myVote` THEN `DELETE .../vote`; and SHALL show the returned `score` and highlight the control that matches the returned `myVote` (`aria-pressed`), as the captures draw
    - `myVote` 0, up → PUT 1, score+1; `myVote` 1, up → DELETE, score-1; `myVote` 1, down → PUT -1, score-2; the same post's card in the feed and the Post screen show the same score after either changes
17. WHILE a vote request is in flight THEN the system SHALL disable that post's or comment's two controls; IF the answer is 429 THEN it SHALL show "Muitos votos em pouco tempo. Tente de novo em instantes."; IF 409 `content_removed` THEN it SHALL reload the item and show its removed state; IF 403 (banned or not allowed) THEN it SHALL show "Você não pode votar agora."

### S4: comment and reply (P1)

**Acceptance Criteria**

18. WHEN a user types in "Escreva um comentário…" and uses "Enviar comentário" THEN the system SHALL send `createComment` with `{body}` and no `parentId`, clear the field, and show the new comment at the end of the roots (its page loaded or not: if later roots are not loaded yet it SHALL show it after the loaded ones and keep `nextCursor`)
    - empty or only blanks → the button is disabled and nothing is sent; 5001 characters → "No máximo 5000 caracteres." and nothing is sent
19. WHEN a user uses "Responder" on a comment THEN the system SHALL show "Respondendo a @nick" with a "Cancelar" button above the composer and focus the field; WHEN they send THEN it SHALL send `parentId` and show the reply under that comment; WHEN they use "Cancelar" THEN the composer returns to a root comment
    - "Responder" is absent on a comment of depth 6 or more (API: 422 `max_depth_exceeded`)
20. IF `createComment` answers 422 `max_depth_exceeded` THEN the system SHALL show "As respostas chegam até o nível 6."; IF 409 `content_removed` "Este conteúdo foi apagado ou removido."; IF 403 "Você não pode comentar agora."; IF 429 "Muitos comentários em pouco tempo. Tente de novo em instantes."; IF 400 `validation_failed` the first `errors[].detail`; each leaves the typed text in the field
21. WHERE the post is not `ACTIVE`, THE composer SHALL not be shown

### S5: edit and delete what is mine (P2)

**Acceptance Criteria**

22. WHERE the viewer is the author of an `ACTIVE` post, the "Mais opções" button of the Post header SHALL open a menu with "Editar" and "Apagar"; for any other viewer the button SHALL NOT be shown; each of the viewer's `ACTIVE` comments SHALL have the same "Mais opções" menu
23. WHEN the author uses "Editar" on a post THEN the system SHALL show title and body in fields with the current text and "Salvar" and "Cancelar"; WHEN they save THEN it SHALL send `updatePost` with the changed fields, show the new text and "· editado"; "Cancelar" SHALL discard the changes; on a comment the same with the body only
    - title of 2 characters → "O título precisa ter de 3 a 150 caracteres." and nothing is sent; unchanged text → "Salvar" disabled
24. IF `update*` answers 422 `edit_window_closed` THEN the system SHALL show "O prazo de 15 minutos para editar terminou." and keep the editor open; IF 409 `content_removed` it SHALL show the removed state
25. WHEN the author uses "Apagar" THEN the system SHALL open a dialog "Apagar este post?" or "Apagar este comentário?" with "Cancelar" and "Apagar"; WHEN they confirm THEN it SHALL send `deletePost`/`deleteComment`; a post leads back to the feed without it, a comment shows "[apagado pelo autor]" in its place; "Cancelar" and Escape SHALL close the dialog and send nothing

### S6: report (P2)

**Acceptance Criteria**

26. WHEN a viewer uses "Denunciar" on a post, or the flag on a comment that is not theirs THEN the system SHALL show the sheet in `.specs/features/web-feed-post/captures/post-denuncia.png` (`.specs/features/web-feed-post/captures/post.dc.html`) with the title "Denunciar post" or "Denunciar comentário", the quote of the title or of the comment's text, the four reasons Spam, Ofensivo, Fora do assunto and Outro with the hints of the capture, and "Detalhes (opcional)" with `N/300`
27. WHEN a viewer uses "Enviar denúncia" without a reason THEN the system SHALL show "Escolha um motivo para enviar." and send nothing; WHEN with a reason THEN it SHALL send `reportPost`/`reportComment` with `{reason, details}` (`details` cut at 300), and on 204 show the sheet in `.specs/features/web-feed-post/captures/post-denuncia-enviada.png` ("Denúncia enviada", "A moderação vai analisar. Obrigado por ajudar a manter o fórum em ordem.", "Fechar")
28. IF `report*` answers 409 `already_reported` THEN the system SHALL show "Você já denunciou isto." (AD-071); IF 429 "Muitas denúncias em pouco tempo. Tente de novo em 2 minutos."; IF 403 "Você não pode denunciar agora."; each leaves the sheet open with its choices
29. WHEN the viewer uses "Cancelar", the close button, or Escape THEN the system SHALL close the sheet, send nothing, and return focus to the control that opened it

### Across the screens

30. The system SHALL work at 390 px (the captures' size) and at 1280 px, with the content at most 72ch (AD-068, AD-069), every control at least 44 px, and every colour from the theme tokens
31. The system SHALL show no `useEffect` in these screens; IF one becomes unavoidable THEN the build stops and asks (`packages/web/CLAUDE.md`)
32. WHEN `pnpm check` and `./gradlew check` run THEN both SHALL pass, and `openapi.json` SHALL match the code (`OpenApiContractTest`)

## Out of scope

| Excluded | Why |
| --- | --- |
| The Create-post screen (`Novo`), attachment upload and EXIF removal | its own plan; the roadmap lists them apart |
| Search, notifications, profile content, moderation queue, admin | each has its own prototype artboard and plan |
| A period selector for "Top" | AD-071; the prototype draws none |
| The author's "mod" badge | AD-071 |
| Showing an attachment inline (image, video, preview) | AD-039 forbids it |
| Optimistic updates of votes | the server's `score` and `myVote` are the truth; revisit if the wait is felt |
| Sample data for the prototype's posts | user: "Não, uso o que a API já tem" |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Time under 1 minute and plural of days | "agora"; "há N dias" for N > 1 | the prototype's formatter prints "há 2 dia" for sample data only | n |
| Text for a post or comment deleted by its author | "[apagado pelo autor]" in the style of the removal line | the prototype draws only "[removido pela moderação]" | n |
| Author of erased content | `@usuário removido` | `author` is null for it; no prototype state | n |
| "Editar" is offered at any age; the API's 15-minute rule answers 422 | sentence of criterion 24 | the client clock may differ from the server's | n |
| The feed keeps `?cat=&sort=` when going to a post and back | back arrow returns to the same list | the prototype's arrow links to the plain feed | n |
| Comment count caption "N comentários" | `1 comentário` for one | Portuguese plural | n |
| Votes wait for the server (no optimistic update) | controls disabled while sending | simplest correct behaviour | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| "mod" badge on a post's author | nothing | y - AD-071 |
| "Top" with no period | "Top" of the API's default `week`, no control | y - AD-071 |
| a finite list | infinite scroll | y - AD-071 |
| "Mais opções" always, no function | menu "Editar" / "Apagar", only for the author; the same on the viewer's comments | y - AD-071 |
| "Você já denunciou isto (already_reported)." | "Você já denunciou isto." | y - AD-071 |

## Sources

- Design prototype "Fórum universitário — protótipo de design", artboards `Main` and `Post` (https://claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA, version `1796559159-adc6`, read 2026-12-07) - binding - the two screens, the report sheet and their states
- ![Feed, light](captures/main-light.png) - binding - the Feed at 390 px
- ![Feed, dark](captures/main-dark.png) - binding - the Feed in dark mode
- ![Post, light](captures/post-light.png) - binding - the Post at 390 px
- ![Post, dark](captures/post-dark.png) - binding - the Post in dark mode
- ![Report sheet](captures/post-denuncia.png) - binding - the sheet with the "Escolha um motivo" error
- ![Report sent](captures/post-denuncia-enviada.png) - binding - the sheet after sending
- `.specs/features/web-feed-post/captures/main.dc.html`, `post.dc.html` - binding - structure and labels of the artboards
- Known defect of the source, not to be copied: in `main-*` the chips row is squeezed vertically; the chips are 44 px tall in the code (as in `web-foundation`)
