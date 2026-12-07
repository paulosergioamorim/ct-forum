# Review: web-foundation

Reviewed: every commit after a50154a (up to c905ed3), working tree clean.

## Verdict

Mostly implemented and correct, with one spec criterion not implemented (3, renewal refused) and several smaller gaps. The build is green and the screens match their captures, except for the differences listed below. Nothing here needs a redesign; the fix pass should do problems 1 to 3 and add the missing tests (problem 5).

## How it was checked

- `pnpm check` in `packages/web`: passes (61 tests in 14 files, build OK).
- A clean clone of the repo in the scratchpad (`/tmp/claude-1000/s/354749778424/scratchpad/clone`): `pnpm install --frozen-lockfile` and `pnpm check` pass, so criteria 8 and 34 hold. The CI job itself was not run.
- The running app (Vite on :5173, Keycloak :8180, API :8080) driven by headless Chromium at 390x844 (scale 2), 1280, 1024, 1023 and 389 px, light and dark, as `student` and `moderator`. Each capture was compared with its screenshot (script in the scratchpad, shots in `/tmp/claude-1000/s/354749778424/scratchpad/shots/`).
- Stubbed in the browser (Playwright `route`, no data changed): `GET /api/v1/me` as 429, as a network abort, and as a permanent 401. I edited the copy of the OIDC user in the browser's `sessionStorage` to expire in 20 s, once with the real refresh token and once with a bogus one. The Markdown component was mounted in the real page with a 100-row wide table (imported through the Vite dev server).
- The realm of the running Keycloak was read through the admin API (read only): `loginTheme=forum`, `rememberMe` and `resetPasswordAllowed` true.
- The only writes were ordinary logins and one wrong-password attempt (Keycloak sessions and login events). I did not submit the registration or the reset-password form (they create a user and send mail), and I did not run `KeycloakLoginTest` (Testcontainers would start a second Keycloak and Postgres, which the task forbids).

## Request, sentence by sentence

1. "pnpm, React 19, TanStack Query, React Router v8 Data Mode, Kubb generating the TanStack Query hooks, Vite, Vitest, a Markdown lib": all present (`package.json`, `router.tsx` uses `createBrowserRouter` and `react-router/dom`, 44 hooks generated for 44 `operationId`).
   "Nuqs for query parameters, React Hook Form": not installed. The plan puts them out of scope (no screen uses them, AD-067), and the user approved the plan. Not a defect, but the request names them.
2. "puxe a documentação mais recente / Tanstack Query": done.
3. "valibot instead of zod": superseded by message 5 (plugin-zod with zod/mini). `kubb.config.ts` has `pluginZod({ mini: true })`. Nothing imports `zod` by hand.
4. "react-oidc-context, biome, shadcn with tailwindcss": present. shadcn is only `components/ui/button.tsx` (no `components.json`); enough for now.
5. The attached design prototype: shell, login, 404 and 403 built (see below); the other seven screens are later plans.

## Criteria

| # | Result | Evidence |
| --- | --- | --- |
| 1 | pass | Anonymous `/posts/abc` goes to Keycloak with `response_type=code`, `client_id=forum-web`, S256, redirect_uri on :5173; lands on `/posts/abc` after login. Test `oidcSettings.test.ts` checks the URL parameters. |
| 2 | pass | After login the address is `/posts/abc`, no `code` or `state`; nickname shown. `onSigninCallback` (replace) is untested (problem 5). |
| 3 | partial | 401 on `getMe`: the app removes the user, goes to Keycloak once, and a second 401 shows the error state with `detail` (stub, verified live). Token cannot be renewed: NOT implemented (problem 1). |
| 4 | pass | `tokenSource.test.ts`: 29 s waits for renewal, 120 s and 60 s do not; real run: a user expiring in 20 s sent `grant_type=refresh_token` before `/api/v1/me`. |
| 5 | pass | Bearer sent (seen in the live requests); `client.test.ts` covers 400 with `errors`, non-JSON 502 as `unknown`, network as status 0. |
| 6 | pass | 44 operationIds, 44 hooks; `specCheck.test.ts` fails on a duplicate or missing id, and `generate` runs `checkSpec.ts` first. |
| 7 | pass | `/api/v1/me` on :5173 without a token is 401; with the token the API answers. |
| 8 | pass | See above (clean clone). |
| 9 | pass | Tokens in `index.css` equal the spec values; fonts loaded with weights 500, 600 and 400, 700; `tokens.test.ts` checks six tokens per theme and the hex ban in `.tsx`. |
| 10 | pass | Dark system with no choice is dark; toggle persisted `forum.theme=dark` and survived a reload. |
| 11 | pass | Shell matches `main-light` and `main-dark` (header, mark, theme and bell buttons, five destinations). The feed content and the "3" badge differ only because the page is a placeholder and the student has no unread notifications. |
| 12 | pass | Destinations, `aria-current` (Início not current on `/posts/abc`, Perfil current on `/profile`). |
| 13 | pass | 1024 px: left rail, 207 px wide links, no bottom bar; 1023 and 389 px: bottom bar, `scrollWidth` equals the window (no horizontal scroll). Content box is 720 px (72ch). Verified live only; no test (problem 5). |
| 14 | pass | `/profile` shows `@moderator` and roles; "Sair" ended the session and the origin redirected to the Keycloak login. No test for "Sair" (problem 5). |
| 15 | pass | Theme and bell buttons 44x44, nav links 52x52 / 48 high. Real axe on `/` and `/profile` (light and dark, including contrast): no violations. The jsdom test turns contrast off and covers only `/`. |
| 16 | pass | Matches the 404 captures except for the removed "simular" strip (AD-068). |
| 17 | pass | STUDENT: `/admin` and `/moderation` 403; MODERATOR: `/moderation` opens, `/admin` 403 ("papel MODERATOR, STUDENT"); the page matches the 403 capture. ADMIN covered by tests only. |
| 18 | pass | 429 shows the `detail` and "Tentar novamente", which repeats the call and shows the content; network abort shows "Sem conexão com o servidor." |
| 19 | pass | Loading and "Nada por aqui." covered by `QueryState.test.tsx`; no page uses a list yet. |
| 20, 21 | pass | `problemPages.test.tsx`; "Entrar com outra conta" is the same `signoutRedirect`. |
| 22 | pass | No read of token claims in `src`; roles come from `useGetMe`. |
| 23-26 | pass | Tests plus the real browser: a 100-row table (750 px wide) sits in a box with `overflow-x: auto`, the page stays 390 px. |
| 27 | partial | All listed texts are there, but see problem 2. |
| 28 | pass | Wrong credentials and empty fields show the messages in the captures' layout. |
| 29, 30, 31 | not exercised | Registration, reset and "Lembrar-me" forms render in the theme, and the realm has the flags. I did not submit them (would write data or send mail). The `@uni.edu.br` validator was not touched by the diff. |
| 32 | partial | Prefers-color-scheme works (verified light and dark) and "realm: forum" is gone, but see problem 3. |
| 33 | pass | Both realm files carry the flags and the post-logout URI; the running realm has them. `KeycloakLoginTest` not run. |
| 34, 35 | pass | CI `web` job reads `.nvmrc` (22.22) and runs `--frozen-lockfile` and `pnpm check`; `CLAUDE.md`, README, ROADMAP updated; `structure.test.ts` lists the allowed `src` folders. |

## Problems

1. **Criterion 3, renewal refused, not implemented (medium).** The spec says: if the token cannot be renewed, clear the stored user and send the visitor to Keycloak once (and the state diagram has Authenticated to Anonymous on "renewal refused"). With the refresh token replaced by a bogus one and the access token about to expire, the SPA stays on the same URL and shows "Não foi possível entrar / Invalid refresh token" with a retry button; the stored user stays in `sessionStorage`, and there is no redirect. `main.tsx` wires only `restartLogin` to a 401, `oidc-client-ts` has no handler for `addSilentRenewError`, and `tokenSource` lets the rejection through. A real session whose refresh token expires will hit this. No test covers it.
2. **Login page differs from its capture (low).** Against `login-light.png`: the username field has no placeholder (`seu.nome@universidade.edu.br` in the capture, `placeholder` is null in the page); there is no theme toggle button at the top right (the capture has it; criterion 32 asks only for the `prefers-color-scheme` rule, so this is arguable); "Novo por aqui? Registrar-se" is a separate box instead of the bottom strip of the same card; the "Lembrar-me" checkbox has no bordered box. The text list of criterion 27 is complete.
3. **Criterion 32, realm name visible in the tab title (low).** The login, registration and reset pages have the title "Entrar em Forum (dev realm - dev-only users and passwords)", which is the realm's `displayName`. The spec says the page SHALL NOT show the name of the realm. The body does not show it.
4. **Real axe: serious `label-content-name-mismatch` on the 404 and 403 pages (low).** The logo link in `StandalonePage` has `aria-label="Ir para o feed"` while its visible text is "CT Fórum". Criterion 15 names only `/` and `/profile`, which are clean, so this is outside the criterion, but it is a serious violation on two shipped pages.
5. **Test gaps (medium for the first, low for the rest).** These rules would not fail a test if broken:
   - `router.tsx` is never tested. Tests build their own routers, so removing `guarded(...)` from `/admin`, swapping the roles of the two guarded routes, dropping a route, or moving `/posts/:postId` outside `RequireLogin` fails nothing. The route table is the contract of the plan's Surface section.
   - "Sair" on `/profile` (criterion 14) and the page titles and "Em construção" text (criterion 12) have no test.
   - `onSigninCallback` (removes `code` and `state` with `replace`, criterion 2) and `restartLogin` (removes the user, redirects, criterion 3) in `main.tsx` have no test.
   - Criterion 13 (breakpoints, 72ch) and the 44 px size of criterion 15 are checked by nothing automated; the axe test runs only on `/`, with contrast off.
   - The Markdown ftp rule: the test uses a bare `ftp://` address, which GFM never autolinks, so it passes whatever `isAllowedLink` does; `isAllowedLink` is tested with `vbscript:` but not `ftp:`. Adding `ftp:` to `ALLOWED_SCHEMES` would fail nothing. The 100-row table test only checks the class `overflow-x-auto` (jsdom has no layout); the behavior itself is fine in a real browser (checked above).
   - The `#`-hex test reads only `.tsx` and the theme test checks six tokens per theme, not the whole list of criterion 9; adequate but narrow.
6. **Minor deviations from the plan text (low).** Door 1 says `@kubb/*` 5.x; `package.json` has `@kubb/plugin-fetch ^6.8.2` and `@kubb/plugin-ts ^6.0.10` (the build and the clean clone work). The request names nuqs and React Hook Form, which are not installed (planned, see above).

## What I could not check

- Registration refusing `a@gmail.com`, the reset mail in Mailpit, and "Lembrar-me" keeping the session (criteria 29 to 31): not submitted, to avoid writing to the running data.
- `KeycloakLoginTest` and the GitHub Actions run.
- ADMIN opening both areas in the browser (covered by the unit test only; no `admin` login was done).
