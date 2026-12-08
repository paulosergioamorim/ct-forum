# Web notifications

**Approved**: 2026-12-08 - user: "Aprovado, pode construir"
**Settled mid-build:** none
**Review:** sent at 2004417
**Fix pass:** done - "Marcar todas" now looks disabled (opacity, not-allowed cursor) and the failed next-page toast says the refusal's detail instead of a fixed sentence; the unread-index EXPLAIN and the scroll-append test were left out (not asked by a criterion)

## Problem

A student who is answered or mentioned has no way to read it. The API records the notifications (`notificacao-mencao`) and serves them (`listNotifications`, `getUnreadNotificationCount`, `markNotificationRead`, `markAllNotificationsRead`), and the bell in the header already shows the unread count, but the bell and the "Notificações" button of the navigation lead to `/notifications`, a placeholder that says "Em construção". The count goes up and nobody can see what it counts. The API also cannot list only the unread ones, so a screen that wants "Não lidas" (as the prototype draws it) cannot ask for it without loading everything.

The source gives no numbers of use. It gives the prototype artboard `Notificacoes`, with tabs "Todas" and "Não lidas (N)", a button "Marcar todas" and a card per notification.

When this ships, a student opens the bell, sees who replied to or mentioned them, newest first, with the unread ones marked "NOVA"; opens one and lands on the post, with that notification now read and the bell lower by one; narrows the list to the unread ones; or marks all as read in one tap.

## Shape

This reuses the generated hooks of the notification routes, `QueryState`, `useNearEnd`, `relativeTime`, `ThemeToggle`, the `ownHeader` mechanism of `AppShell` (as Search) and the bell's `getUnreadNotificationCount`; the rules that change an outcome (the sentence of each notification, which card state it is, which pages a read changes) live in plain modules of `features/notifications` and the filter lives in the service, both reached by the unit and the integration tests.

1. visitor opens `/notifications` (bell or navigation) -> `NotificationsPage` (new) - shows the tab asked (`Todas` by default) and its list
2. `NotificationsPage` -> `useNotifications` (new) -> `listNotifications` (exists, door 1) - one page at a time by `nextCursor`, with `unread=true` on the tab "Não lidas"
3. `NotificationService` (exists) - filters `read_at IS NULL` when `unread` is true, in the order and cursor it has, reading `notification_unread_idx` (door 2); reads the posts and comments the page is about from `PostService` and `CommentService` (exists), whose `ContentTargetDto` now carries `parentCommentId` (door 3), and answers each reply with `replyTo` (`POST` or `COMMENT`)
4. out: `NotificationCard` (new) per item, its text from `notificationRules` (new); `QueryState` (exists) for loading, error and empty; `useNearEnd` (exists) asks for the next page
5. the visitor opens a card -> `markNotificationRead` (exists) and `/posts/:postId` (exists); on success the lists and `getUnreadNotificationCount` are refetched
6. the visitor uses "Marcar todas" -> `markAllNotificationsRead` (exists); on success the same refetch

```mermaid
sequenceDiagram
    participant V as Visitor
    participant P as NotificationsPage
    participant H as useNotifications
    participant A as listNotifications API
    participant S as NotificationService
    participant I as notification_unread_idx
    participant PS as PostService
    participant CS as CommentService
    participant R as notificationRules
    participant C as NotificationCard
    participant Q as QueryState
    participant N as useNearEnd
    participant M as markNotificationRead
    participant L as markAllNotificationsRead
    participant T as /posts/:postId
    V->>P: 1. opens /notifications, tab Não lidas
    P->>H: 2. unread=true
    H->>A: GET /api/v1/notifications?unread=true
    A->>S: 3. list(sub, cursor, limit, unread)
    S->>I: read_at IS NULL, id DESC
    S->>PS: targets of the posts
    S->>CS: targets of the comments, with parentCommentId
    S-->>A: items, nextCursor
    A-->>H: items, nextCursor
    H-->>P: 4. pages
    P->>R: sentence, state of each card
    P->>C: one card per item
    P->>Q: loading, error, empty
    N->>H: next page near the end
    V->>P: 5. opens a card
    P->>M: POST /notifications/{id}/read
    P->>T: goes to the post
    V->>P: 6. uses Marcar todas
    P->>L: POST /notifications/read-all
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `ContentTargetDto` gains `parentCommentId`; `ContentModerationService` loses `postTargets` and `commentTargets`, so `NotificationService`, `ReportService` and `ReportQueueService` call `PostService` and `CommentService` (the same lookups, one query per kind); `unread` is a new optional filter on an existing list |
| stored data | an index is replaced (door 2); no row changes, nothing to backfill |
| readers | the bell (`AppShell`) and the new screen read `getUnreadNotificationCount` and refetch it after a read; `AccountEraser` and `ExportService` do not read the index; the report queue ignores `parentCommentId` |

```mermaid
erDiagram
    UserProfile ||--o{ Notification : "receives"
    Notification }o--|| Post : "points at"
```

New: nothing - read only. One-way constraints: none on columns; one index replaced (door 2).

The screen has two states a card moves through, which the sentence and the look follow:

```mermaid
stateDiagram-v2
    [*] --> Unread
    Unread --> Read : the card is opened or "Marcar todas"
    Read --> [*]
```

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /api/v1/notifications` | `cursor`, `limit` (1 to 50, default 20), `unread` (boolean, default false) | `NotificationPage` (`items`, `nextCursor`); each item gains `replyTo` (`POST`, `COMMENT` or null) | 200; 400 for a bad `limit`, a bad cursor or a value of `unread` that is not a boolean; 401 without a token | any logged-in user, for their own notifications only |
| `/notifications` (SPA) | none | the screen | 200; 302 to Keycloak without a token | any logged-in user |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. the `unread` parameter of a consumed route | `unread` query parameter, boolean, optional, default `false`, in `openapi.json`; `?unread=true` lists only `read_at IS NULL` | `status=UNREAD\|ALL` (an enum with one real value over a boolean) and a separate route `/notifications/unread` (a second contract with the same page shape) |
| 2. the index of the unread list | `V35`: `DROP INDEX notification_unread_idx; CREATE INDEX notification_unread_idx ON notification (recipient_sub, id DESC) WHERE read_at IS NULL` | keeping `(recipient_sub) WHERE read_at IS NULL` (the planner reads the unread ones and sorts them in memory, which grows with the user's unread backlog) and a full `(recipient_sub, read_at, id DESC)` index (it keeps every read row, which are the majority) |

| 3. the kind of what a reply answers, in a consumed response | `NotificationResponse.replyTo`: `POST` or `COMMENT` for a `REPLY`, `null` for a `MENTION`, required and nullable (AD-064 3); computed at read time from `ContentTargetDto.parentCommentId` (null for a post and for a root comment) | storing the kind in `notification` (a migration and old rows with no value to backfill) and keeping "respondeu a você" (a vaguer sentence and a departure from the prototype) |

- Nothing else in this change is hard to reverse: `POST /read` and `POST /read-all` stay as they are (AD-087), the generated client is not committed (AD-070), and the screen adds no stored data.

## Criteria

### S1: A client can list only the unread notifications (P1)

The API answers `GET /api/v1/notifications?unread=true` with the caller's unread notifications, in the order and with the cursor it already has, and says for each reply whether it answers a post or a comment. It starts with a commit that only moves where the targets are read from.

**Acceptance Criteria**

1. WHEN a user calls `GET /api/v1/notifications?unread=true` THEN the API SHALL list only their notifications that are not read, newest first, and say `read: false` on each
   - 3 unread and 2 read → 3 items; after one of the 3 is marked read → 2 items; a user with none unread → `items: []` and `nextCursor: null`
2. WHEN `unread=true` and `limit` is smaller than the unread ones THEN the API SHALL page over the unread ones alone, by `nextCursor`
   - from the newest, order unread `a`, read `b`, unread `c`, read `d`, unread `e`: `limit=2` → `a`, `c` with a cursor; that cursor → `e` and `nextCursor: null`
3. WHEN `unread` is missing or `false` THEN the API SHALL list every notification of the caller as today
   - the same 5 of criterion 1 with `unread=false` → 5 items, read and unread
4. IF `unread` is not a boolean THEN the API SHALL answer 400 as problem JSON
   - `unread=abc` → 400; `unread=` with no value → 400; `unread=TRUE` is the framework's decision and follows it
5. The API SHALL never list a notification of another user, with or without `unread`
   - user A has 1 unread, user B has 2 unread: A calls with `unread=true` → 1 item
6. The count of `getUnreadNotificationCount` SHALL equal the number of items a client collects by paging `unread=true` to the end
   - 45 unread, `limit=20` → pages of 20, 20 and 5, and a count of 45
7. WHEN the API's `openapi.json` is generated THEN it SHALL declare `unread` as an optional boolean query parameter with default `false`, and `OpenApiContractTest` SHALL pass; the web client generated from it SHALL expose `unread` in the query of `listNotifications`
8. WHEN the content module is asked for the author, state and preview of posts and comments THEN `NotificationService`, `ReportService` and `ReportQueueService` SHALL ask `PostService.targets` and `CommentService.targets`, and `ContentModerationService` SHALL only remove (`removePost`, `removeComment`), with no change in what any route answers
   - the existing tests of the notification list, the reports and the report queue pass unchanged; `ModularityTest` and `ContractArchitectureTest` pass; the statements counted for a page of notifications do not change
9. The `ContentTargetDto` of a post SHALL have `parentCommentId` null; that of a root comment, null; that of a reply, the id of the comment it answers
   - post `p` → null; comment `c1` on `p` → null; comment `c2` answering `c1` → `c1`
10. WHEN a `REPLY` notification is listed THEN `replyTo` SHALL be `POST` if its comment answers the post and `COMMENT` if it answers another comment; for a `MENTION` it SHALL be null
    - bob comments on alice's post → alice's notification: `REPLY`, `replyTo` `POST`; carol answers bob's comment → bob's notification: `REPLY`, `replyTo` `COMMENT`; dave mentions alice in a post → `MENTION`, `replyTo` null

### S2: A student reads their notifications and opens one (P1)

`/notifications` lists the notifications, newest first, and opening one leads to its post and marks it read.

**Acceptance Criteria**

11. WHEN a logged-in user uses the bell or the "Notificações" destination THEN the app SHALL show the screen in `.specs/features/web-notifications/captures/notificacoes-todas-light.png` (`notificacoes-todas-dark.png` in the dark theme) at 390 px wide, with the title "Notificações" in place of "Avisos", and SHALL keep the bottom navigation bar on a phone
12. WHEN the screen is wider than 1024 px THEN the app SHALL show the shell as on the other screens (rail on the left, header on top), with the list in the content column
13. WHEN the list is loading THEN the app SHALL show the loading state of `QueryState`; IF the load fails THEN it SHALL show the error in place, with a way to try again, and no toast
14. WHEN the user has no notification THEN the app SHALL show "Nenhuma notificação" with "Respostas e menções aparecem aqui." under the tab "Todas"
15. The app SHALL write each card as `notificationRules` says, for `type`, `sourceType`, `status`, `actor` and `preview`:
    - `REPLY` with `replyTo` `POST`, actor `rafa_lima`, `ACTIVE` → "@rafa_lima respondeu ao seu post", then the preview, then the age (`relativeTime`)
    - `REPLY` with `replyTo` `COMMENT`, actor `marina_s`, `ACTIVE` → "@marina_s respondeu ao seu comentário"
    - `MENTION` on a `COMMENT`, actor `prof_helena`, `ACTIVE` → "@prof_helena mencionou você em um comentário"
    - `MENTION` on a `POST`, actor `coord_lab`, `ACTIVE` → "@coord_lab mencionou você em um post"
    - `actor` null, `ACTIVE` → "Alguém" in place of "@nickname"
    - `preview` null, `ACTIVE` → no excerpt line
    - `status` `DELETED_BY_AUTHOR` or `REMOVED_BY_MODERATOR` → the headline with "Alguém", the removed icon and "[conteúdo removido]" struck through, no excerpt
16. WHILE a notification is unread THEN the card SHALL show the badge "NOVA" and the unread look of the capture; WHILE it is read it SHALL show neither
17. WHEN the user reaches the end of the list and `nextCursor` is not null THEN the app SHALL ask for the next page and append it, with no button; IF that request fails THEN it SHALL show "Carregar mais" to try again and a toast with the refusal
18. WHEN the user opens a card THEN the app SHALL go to `/posts/:postId` of that notification and ask the API to mark it read; WHEN the API answers 204 THEN the lists and the bell's count SHALL be refetched, so the bell is lower by one
    - an unread card with `postId` P → the post P opens, and back on `/notifications` the card has no "NOVA"; a read card → the post opens and nothing changes
19. IF marking as read is refused THEN the app SHALL show the refusal in a toast and keep the card as it was
    - 403 `user_banned` → toast, card still "NOVA"; 404 `notification_not_found` → toast
20. WHEN the user uses the arrow "Voltar" of the header on a phone THEN the app SHALL go to `/`; WHEN the user uses the theme toggle THEN the theme SHALL change as on the other screens
21. WHEN a user without a token opens `/notifications` THEN the app SHALL send them to Keycloak, as the other routes

### S3: A student narrows to the unread ones and marks all as read (P1)

The tabs "Todas" and "Não lidas (N)" and the button "Marcar todas" work, and the bell follows.

**Acceptance Criteria**

22. WHEN the user uses the tab "Não lidas" THEN the app SHALL list the notifications with `unread=true`, show the tab pressed as in `.specs/features/web-notifications/captures/notificacoes-nao-lidas-light.png`, and the label SHALL read "Não lidas (N)" with N from `getUnreadNotificationCount`; WHEN the user uses "Todas" THEN the full list SHALL come back
23. WHEN the user uses "Marcar todas" THEN the app SHALL ask the API to mark every one read and, on 204, refetch the lists and the count, so the cards lose "NOVA", the tab reads "Não lidas (0)" and the bell shows no number
24. WHILE nothing is unread THEN "Marcar todas" SHALL be disabled
25. WHEN the tab "Não lidas" has no item THEN the app SHALL show the state in `.specs/features/web-notifications/captures/notificacoes-tudo-em-dia.png` ("Tudo em dia" and "Nenhuma notificação não lida.")
26. IF "Marcar todas" is refused THEN the app SHALL show the refusal in a toast and leave the lists as they were
    - 403 `user_banned` → toast, count unchanged
27. WHEN a notification is read from another tab or window and the user comes back to this one THEN the app SHALL show it read, as any query refetched on focus

## Out of scope

| Excluded | Why |
| --- | --- |
| Filters by type (reply, mention) | not drawn in the prototype; the API has no filter for it |
| Real-time push, polling | the user: no polling; new items arrive on focus or when the screen opens |
| An anchor or highlight on the comment (`sourceId`) | the post screen has no deep link to a comment; a future item |
| "Marcar como não lida" | not drawn, no route; the reason `POST` stays (AD-087) |
| Changing `POST /read` to `PUT` | investigated and kept, AD-087 |
| Notification preferences | not drawn |
| An optimistic update of the lists | the click leaves the screen; the lists are refetched when the API answers (Assumptions) |
| The six sample notifications of the prototype | AD-086 (7) |
| Renaming the checks of V5, V6, V7, V8, V22 and V29 | AD-085: an applied migration is not edited, and the names already match |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| The page size of the screen | `limit=20` | the API default; the moderation queue uses 20 | n |
| The refetch on window focus refetches every loaded page | default of TanStack Query kept; `maxPages` is not set | a list of notifications is short; revisit if it weighs (notes.md) | n |
| `unread=TRUE` (upper case) | whatever the framework converts | it is the framework's conversion, not a product rule | n |
| A card of a removed content is still opened and leads to the post | yes | the post screen shows its own state; Q6 | y |
| Marking read is not optimistic | the lists and the count are refetched when the API answers 204 (criteria 18 and 23) | votes are not optimistic either (`voteCache` writes the server's answer), so it would be a new pattern, and a card opened leaves the screen | y - user: "Ok para segunda dúvida" |
| The headline of a reply | "respondeu ao seu post" or "respondeu ao seu comentário", from `replyTo`; `ContentTargetDto` gains `parentCommentId` | the API did not say what a reply answers; the prototype draws both sentences | y - user: "inserir parentCommentId no DTO" |
| The e2e test | one Playwright spec in `packages/web/e2e` for the list, the tabs, "Marcar todas" and a read from the card, against stubbed routes as `toasts.spec.ts` does | the repo's way of testing a screen in a browser | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| title "Avisos" | "Notificações" | y - AD-086 |
| no bottom navigation bar | the bar stays on a phone | y - AD-086 |
| a list with no end | infinite scroll, "Carregar mais" only when a page failed | y - AD-086 |
| a removed content: the sentence "Um comentário que mencionava você foi removido" | the normal headline with "Alguém" and "[conteúdo removido]" struck through | y - AD-086 |
| "Marcar todas" always enabled | disabled while nothing is unread | y - AD-086 |
| the "Todas" tab with no empty state | "Nenhuma notificação" / "Respostas e menções aparecem aqui." | y - AD-086 |
| six sample notifications | the real ones of the API | y - AD-086 |
| only a 390x844 layout | desktop layout from 1024 px, as the other screens | y - AD-068 |

## Sources

- Design prototype "Fórum universitário — protótipo de design", https://claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA, version `1796759185-6772`, read 2026-12-08 - binding - artboard `Notificacoes` (sha256 `d507b2d7281660d2b90845389a0d0bff0f330cf2c5534dbc9a46af83a4c0ef9f`)
- ![Notificações, Todas, tema claro](captures/notificacoes-todas-light.png) - binding - the list with unread, read and removed cards
- ![Notificações, Todas, tema escuro](captures/notificacoes-todas-dark.png) - binding - the same in the dark theme
- ![Notificações, Não lidas](captures/notificacoes-nao-lidas-light.png) - binding - the tab "Não lidas" pressed, only the unread cards
- ![Notificações, Tudo em dia](captures/notificacoes-tudo-em-dia.png) - binding - the empty state of "Não lidas"
- `captures/notificacoes.dc.html` - binding - the artboard source, copied as read; `captures/render.mjs` makes the PNGs (390x844, scale 2)
- `.specs/features/web-notifications/notes.md` - the grilling answers Q1 to Q7, and the pros and cons of infinite scroll
