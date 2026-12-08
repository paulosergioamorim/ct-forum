# Review: web-notifications

Range: every commit after ed3ac29 (b8f73b2, 4db6da6, 73b91b9, 2004417, 51e0cce); the working tree was clean.

## Verdict

Approve with two small fixes. All 27 criteria hold, and the request is covered. No criterion fails in the running app at 390 px or at 1280 px. There are two real problems, both minor, and some tests are weaker than the criteria they name (see "Tests that would not catch a wrong rule").

## Problems

1. **"Marcar todas" looks the same when disabled** (criterion 24, minor). At 390 px, with 0 unread (stubbed), the button has `disabled=true`, but its computed style is `opacity: 1` and `cursor: pointer`. Screenshot `.playwright-mcp/tudo.png` shows it drawn exactly like the enabled button. The rule is met for behaviour and not for what the user sees. Other disabled controls in the repo add a style (`disabled:opacity-60` in `VoteBox` and `CommentComposer`; `disabled:cursor-not-allowed disabled:opacity-40` in `NewPostPage`). `packages/web/src/pages/NotificationsPage.tsx` gives the button none, and the unit test only asserts `.disabled`.
2. **The "next page failed" toast does not carry the refusal** (criterion 17, minor). The criterion says "a toast with the refusal". `nextPageErrorMessage` (`notificationRules.ts`) returns the fixed text "Não foi possível carregar mais notificações." unless the error is a 429. A 500 whose `detail` was "Falha interna." showed the fixed text. This matches `searchRules.nextPageErrorMessage`, so it is a repo convention, but the plan's wording differs. Either change the code or the criterion.

Not a defect, but not proved either: door 2 (the V35 index `(recipient_sub, id DESC) WHERE read_at IS NULL`). V35 applies (the Testcontainers tests ran Flyway), but no test or `EXPLAIN` shows the planner reads the unread list in index order. I did not run `EXPLAIN` on a copy of the database.

## Request, sentence by sentence

| Request | Built | Result |
| --- | --- | --- |
| "desenvolver a feature de notificações no web" | `/notifications` is a real screen (`NotificationsPage`, `NotificationCard`, `useNotifications`, `notificationRules`); the placeholder is gone (`router.tsx`) | ok |
| Q3: feed uses `useInfiniteQuery`, so infinite scroll with `useNearEnd` | `useInfiniteQuery` over `listNotifications`, `useNearEnd`, "Carregar mais" only after a failed page | ok, checked in the browser |
| "anote isso", "anote no ai-mem" | pros and cons are in `notes.md`; I could not check ai-memory from here | notes.md ok, ai-memory not verified |
| Q8: add the unread filter to the API | `unread` parameter, `openapi.json`, V35 index, repository query | ok |
| Q8: investigate `PUT` vs `POST` for `/read` | AD-087 records the investigation and keeps `POST` | ok |
| Q9: follow Q6 | removed content keeps the normal headline, with "Alguém" and "[conteúdo removido]" (AD-086 4) | ok |
| Q11: the navigation bar must be there | `handle.ownHeader`; the bottom bar is visible at 390 px (screenshot) | ok |
| Q10 and Q12 "Ok" | AD-086 items 5 to 8 | ok |
| Convention: named `CHECK` constraints in migrations | AD-085, and a line in `packages/api/CLAUDE.md`; V35 has no check, so nothing to rename; applied migrations untouched | ok |
| "Sim" to the final summary | plan, AD-085, AD-086, AD-087 | ok |

## Criteria, pass or fail

API (criteria 1 to 10): `./gradlew test --tests '*Notification*' --tests '*OpenApiContract*' --tests '*ModularityTest*' --tests '*ContractArchitecture*' --tests '*Report*'` gave BUILD SUCCESSFUL. I read the code for each one.

| # | Result | Evidence |
| --- | --- | --- |
| 1, 2, 3 | pass | `NotificationService.list` filters by `read_at IS NULL` with the same order and cursor; tests `criterion 1/2/3` use the a/b/c/d/e layout of the plan |
| 4 | pass | `onlyUnread` takes a `String`, so `unread=` (empty) is a 400 `validation_failed`; the controller test covers `abc` and empty |
| 5, 6 | pass | tests with two users, and with 45 unread paged 20/20/5 against the count |
| 7 | pass | `openapi.json` has `unread` optional boolean, default false; `OpenApiContractTest` passes; the web hook exposes `unread` (`tsc` passes) |
| 8 | pass | `ContentModerationService` only has `removePost` and `removeComment`; `NotificationService`, `ReportService`, `ReportQueueService` use `PostService.targets` and `CommentService.targets`; `ModularityTest` and `ContractArchitectureTest` pass |
| 9, 10 | pass | tests for post, root comment, reply, and for `replyTo` POST, COMMENT and null |

Web, in the running SPA at http://localhost:5173 with the notification routes stubbed in the browser (`page.route`; the real API is the old build and knows neither `unread` nor `replyTo`). No data was changed; the stubs held their own state.

| # | Size | Result | Evidence |
| --- | --- | --- | --- |
| 11 | 390, light | pass | Matches `notificacoes-todas-light.png`: title "Notificações", tabs, button, the card colours (cream/white unread with shadow, `#f7f0e8` read, no shadow), icons (comment, @, block), "NOVA", `há 9 min`. The bottom bar is present. The removed card reads "Alguém mencionou você em um comentário" plus the struck-through "[conteúdo removido]" (a departure approved in AD-086 4) |
| 11 | 390, dark | pass | Matches `notificacoes-todas-dark.png`: unread `rgb(42,37,34)`, read `rgb(26,26,27)`, light "Todas" tab, sun icon |
| 12 | 1280 | pass | Rail on the left, header with the bell showing 2, list in the content column, no back arrow, one theme toggle |
| 13 | 390 | pass | A slow response showed "Carregando…"; a stubbed 500 showed "Falha interna." with "Tentar novamente", no toast (0), and the retry brought the card back |
| 14 | 390 | pass | `Nenhuma notificação` / `Respostas e menções aparecem aqui.` |
| 15 | 390 | pass | All seven sentences seen or unit-tested: post, comment, mention in a comment and in a post, "Alguém", no excerpt, removed |
| 16 | 390 | pass | "NOVA" only on unread cards; read cards have neither the badge nor the shadow |
| 17 | 390 | pass | 45 stubbed items: page 1 has 20; scrolling asked for cursor 20, which failed; the toast and "Carregar mais" appeared and the 20 cards stayed; the button gave 40; scrolling gave 45 and stopped. The toast text is generic (problem 2) |
| 18 | 390 | pass | Opening an unread card went to `/posts/pn1` and sent `POST read n1`; back, the card had no "NOVA" and the tab went 2 to 1. Opening a read card sent no POST (also unit-tested) |
| 19 | 390 | pass | 403 `user_banned` gave a toast and the card stayed "NOVA" (count stayed 2) |
| 20 | 390 | pass | The arrow went to `/`; the theme toggle switched to dark and back |
| 21 | n/a | not run in a browser | The route is nested in the same guarded parent as the others (`router.tsx` diff); `router.test.tsx` renders it. I did not open it without a token |
| 22 | 390 | pass | "Não lidas (3)" asked `unread=true` and showed 3 cards; matches `notificacoes-nao-lidas-light.png`; "Todas" brought all back |
| 23 | 390 | pass | After "Marcar todas": `POST read-all`, cards lost "NOVA", the tab read "Não lidas (0)" |
| 24 | 390 | pass with problem 1 | Disabled at 0 unread, but with no visible style |
| 25 | 390 | pass | `Tudo em dia` / `Nenhuma notificação não lida.`; matches `notificacoes-tudo-em-dia.png` (the capture draws "Marcar todas" enabled; AD-086 5 changes that) |
| 26 | 390 | pass | 403 gave the toast "Conta banida."; cards still "NOVA" and the tab still "(2)" |
| 27 | 1280 | pass | After marking one read on the "server" and a `visibilitychange` on the window, "NOVA" count went 2 to 1 and the tab to "(1)" |

Also run: `pnpm` gate steps `biome ci`, `tsc --noEmit`, `fallow architecture` (clean); full `vitest run` (green); `playwright test e2e/notifications.spec.ts` (6 passed, phone and desktop). `git status` was clean afterwards.

## Tests that would not catch a wrong rule

- Criterion 17 (next page): `NotificationsPage.test.tsx` only covers a failed page plus "Carregar mais". Nothing tests that reaching the end calls `fetchNextPage`, and nothing tests that a success appends. If `useNearEnd` were unwired, no test would fail (I verified the behaviour by hand).
- Criterion 24: asserts `.disabled` only (see problem 1).
- Criteria 12, 20, 21 and 27, and the dark look and "NOVA" styling of 11 and 16: no automated test. Rules for the sentence (15), empty and tab states (14, 22, 25), hook invalidation (18, 23) and refusals (19, 26) have tests that would fail if the rule were wrong. For example, the `replyTo` assertions in `NotificationServiceTest` fail if `replyTo` were always POST, and the `invalidate` call list fails if the count were not refetched.
- Criterion 17, hook side: the unit tests mock `useNotifications`, so the `unread` parameter reaching the request is covered only by `notifications.test.tsx` (`unread` true/false asserted in the query), which is adequate.

## Notes

- A refused single read (403) still navigates to the post; the criterion only requires the toast and the card kept, which holds.
- Screenshots of this review are in `.playwright-mcp/` (ignored by git).
