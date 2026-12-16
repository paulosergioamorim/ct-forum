# Review: web-route-loaders

Reviewer: fresh subagent, Playwright MCP only, against `pnpm dev` (5173), API (8080), Keycloak (8180). Date: 2026-12-16.

| # | Criterion | Result | Evidence |
| --- | --- | --- | --- |
| 1 | Feed as `student`: no "Carregando…", no login loop, no 401 | PASS | MutationObserver never saw "Carregando"; /me, /categories, unread-count, /posts all 200 |
| 2 | Post by click and by URL opens with title, body, comments | PASS | "Carregando" count 0 both ways; all requests 200 |
| 3 | Buscar, Notificações, Perfil, searches with and without results (desktop and 390 px) | PASS | content present, "Carregando" count 0 after settling; see open point 2 |
| 4 | Progress bar while a loader waits | PASS | with responses delayed 1500 ms: old page stays, `progressbar` "Abrindo a página" by ~250 ms, `aria-busy=true`, gone when the page shows |
| 5 | Missing post shows 404, not the error screen | PASS | "Página não encontrada"; "Algo deu errado" count 0 |
| 6 | Logged out on `/search?q=teste`: one Keycloak redirect, returns to the URL | PASS | no flicker loop; back on `/search?q=teste` |
| 7 | `student` on `/admin` and `/moderation` gets 403 without admin calls; `admin` sees the admin screens with data | PASS | no request to `/api/v1/admin` or `/api/v1/moderation` for the student |
| 8 | `moderator` on `/moderation` | PASS | queue fetched (`status=OPEN`), no "Carregando" |
| 9 | Error screen on a broken render | NOT EXERCISED in the browser | with every `/api/v1` aborted the page showed its own "Sem conexão" (loader swallows failures, as designed); `RouteError.test.tsx` covers the screen |
| 10 | Console | PASS | only expected 404s and the requests the reviewer aborted |

## Open points (not criteria)

1. `/profile`: the "Excluir conta" card still shows "Carregando…" briefly. It reads `/me/deletion`, which answers 404 when there is no pending deletion; a failed query is not cached, so a loader cannot warm it. Left as is.
2. Submitting the search box showed "Carregando" for a moment. Not diagnosed; likely `nuqs` updating its state before the router's navigation finishes. Left as is, to be checked if it bothers.
3. After a full reload the loader's requests are repeated by the page's own hooks (`staleTime` is 0, so the data is stale on mount): `/me`, `/categories`, the post and its comments are fetched twice. Harmless, wasteful. A small default `staleTime` on `queryClient` would remove it; not done, because it changes freshness for the whole app (decision for the user).
