# web-foundation

**Approved**: 2026-12-07 - user: "aprovo"
**Settled mid-build:** `packages/web/CLAUDE.md` forbids `useEffect` without the user's approval (user: "crie um CLAUDE.md para packages/web especializado, mínimo, mas coloque para evitar useEffect o máximo possível, só deve usar useEffect depois da minha avaliação"); the one in `RequireLogin` was approved (user: "2", keep the effect over a router loader with `userManager`); pages are loaded on demand (user: "Use lazy imports nas páginas para carregamento sobre demanda")
**Review:** sent at 30ec75b
**Fix pass:** done - criterion 3 now restarts the login once when a renewal is refused (`auth/session.ts`, tested, and used in the browser with a broken refresh token); the login page gained the placeholder, the theme button, the registration strip joined to the card and the bordered "Lembrar-me", and the realm name left the tab title; the logo link of the 404/403 pages lost its mismatching `aria-label`; added tests for the router (guards, 404, login required, titles), "Sair", `returnToOf`, `session` and axe on `/profile` and both problem pages, and the `ftp:` link form. Not changed: automated checks of the 1024 px breakpoint, 72ch and 44 px (verified in the browser; a browser suite is out of scope) and the 100-row table (verified in the browser)

## Problem

The forum has an API that validates Keycloak tokens, a spec (`packages/api/openapi.json`) written so a client can be generated from it (AD-064), and a design prototype for ten screens. It has no web client: `packages/web` does not exist, so no student can log in, see who they are, or reach any route from a browser. Whoever writes the first screen (feed, post, search) today would also have to decide, alone, how the app logs in and renews its token, where the generated client lives, how errors and the 404/403 screens look, which URLs exist, how dark mode works and how a Markdown body is shown safely (AD-039, AD-040, AD-042 forbid HTML, images and links with other schemes). The request gives no incident or measurement; the evidence is the repo: `ls packages` shows `api` and `infra`, and ROADMAP Fase 4 is one paragraph.

When this ships, a student opens the SPA, logs in on a Keycloak page that looks like the forum, and lands on a shell (header, navigation, light and dark theme, desktop and phone layouts) that knows their nickname and role, shows real 404 and 403 pages, and has a safe Markdown renderer. Every later screen is a plan that only adds content to that shell.

## Shape

Reuses the API's own `openapi.json` (the client is generated, never written by hand), the existing `forum-web` client of the realm (public, PKCE S256) and the shipped `GET /api/v1/me`. Rules that change an outcome (which route a role may open, how a token is attached and renewed, what the Markdown renderer links or refuses) live in plain TypeScript modules under `src/lib` that Vitest reaches without a browser; components only call them.

1. browser opens any route -> `AuthProvider` (door 3, new) - no user in storage: redirects to Keycloak with PKCE S256
2. `Keycloak` (exists) - shows the forum login page (S5), returns to the SPA with `code` and `state`
3. `AuthProvider` (new) - exchanges the code, removes `code`/`state` from the URL, keeps the user in `sessionStorage`, renews with the refresh token before expiry
4. `ApiClient` (door 2, new) - every generated hook calls `fetch` with `Authorization: Bearer`; a Vite proxy sends `/api` to the API in dev
5. `MeController` (exists) - validates the token (audience `forum-api`, AD-065), answers `getMe`
6. `AppShell` (new) - shows nickname and role, the navigation and the route's page; `RouteGuard` (new) lets only `ADMIN` into `/admin` and answers anyone else with the 403 page
7. `Markdown` (new) - turns a post or comment body into React elements with the refusals of AD-039, AD-040 and AD-042 repeated on the client

```mermaid
sequenceDiagram
    participant P as AuthProvider
    participant K as Keycloak
    participant C as ApiClient
    participant M as MeController
    participant S as AppShell
    participant D as Markdown
    P->>K: 1. authorize (PKCE S256), no session
    K-->>P: 2. login page, then redirect with code
    P->>K: 3. token request (code + verifier), later refresh
    C->>M: 4. GET /api/v1/me, Bearer token
    M-->>C: 5. MeResponse (id, nickname, roles, banned, courseId)
    C-->>S: 6. AppShell + RouteGuard by roles
    S->>D: 7. a post or comment body, rendered with the refusals
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | "web client" did not exist; AD-067 and AD-068 name its stack and its departures from the prototype |
| stored data | nothing in the API. In the browser: the OIDC user in `sessionStorage`, the theme choice in `localStorage` |
| realm | `forum-web` gains `post.logout.redirect.uris`; both realm files enable `rememberMe` and `resetPasswordAllowed` and set `loginTheme` to `forum`. The realm is imported only when absent, so an existing dev volume needs `down -v` or the same change in the console |
| infra | `docker-compose.yml` mounts the theme at `/opt/keycloak/themes/forum` |
| CI | `.github/workflows/ci.yml` gains a `web` job |
| readers | the keycloak theme, the SPA shell and every later screen read `getMe` and the generated hooks |

```mermaid
erDiagram
    BROWSER_SESSION ||--|| OIDC_USER : "sessionStorage"
    BROWSER_SESSION ||--o| THEME_CHOICE : "localStorage"
```

New: nothing in the API's data. One-way constraints: the URL scheme of the SPA (door 4).

```mermaid
stateDiagram-v2
    [*] --> Anonymous
    Anonymous --> Authenticating : any route opened
    Authenticating --> Authenticated : code exchanged
    Authenticating --> LoginFailed : callback error
    Authenticated --> Authenticated : token renewed
    Authenticated --> Anonymous : renewal refused or "Sair"
    LoginFailed --> Authenticating : "Tentar novamente"
```

## Surface

Routes of the SPA (bookmarks and links make them a contract). It adds no API route and consumes `getMe`, `getPost` and the rest only through generated hooks.

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `/` | none | feed page ("Em construção" until plan `feed`) | 200; 302 to Keycloak when there is no token | any logged-in user |
| `/search`, `/new`, `/notifications` | none | page "Em construção" | 200; 302 to Keycloak when there is no token | any logged-in user |
| `/profile` | none | nickname, roles, "Sair" | 200; 302 to Keycloak when there is no token | any logged-in user |
| `/posts/:postId` | `postId` | page "Em construção" | 200; 302 to Keycloak when there is no token | any logged-in user |
| `/moderation` | none | page "Em construção" | 200; not `MODERATOR` or `ADMIN`: 403 page | `MODERATOR`, `ADMIN` |
| `/admin` | none | page "Em construção" | 200; not `ADMIN`: 403 page | `ADMIN` |
| any other path | none | 404 | 404 page | anyone logged in (the token is asked first) |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. The stack (AD-067) | `packages/web/package.json`: `react ^19.2.7`, `react-router ^8.5`, `@tanstack/react-query ^5`, `kubb` and `@kubb/*` as the 5.x line resolves them (`plugin-fetch` and `plugin-ts` are 6.x), `zod` (only `zod/mini` imported), `react-oidc-context ^3.3`, `oidc-client-ts ^3.5`, `react-markdown ^10` + `remark-gfm`, `tailwindcss`, shadcn components copied under `src/components/ui`, `@biomejs/biome`, `vitest` | Valibot (the Kubb generator is 0.x); `keycloak-js` (Keycloak-only, no React bindings); ESLint + Prettier (two tools and plugins for the same job) |
| 2. Generated client | `kubb.config.ts` reads `../api/openapi.json`, writes `src/api/generated/` (ignored by git and by Biome, produced by `pnpm generate`, which `dev`, `build`, `test` and `check` run first); names are the `operationId` (`useGetMe`, `getMe`); the one fetch wrapper is `src/api/client.ts` (Bearer, `ProblemDetail` error type) | generated code committed (diff noise on every spec change, the spec is already the committed truth); axios (a dependency the platform `fetch` does not need) |
| 3. Token storage | `oidc-client-ts` `userStore: new WebStorageStateStore({ store: window.sessionStorage })`, `automaticSilentRenew: true`, client `forum-web`, scope `openid`, authority `import.meta.env.VITE_OIDC_AUTHORITY` | `localStorage` (survives the browser, longer exposure to XSS); memory only (every reload sends the user through Keycloak) |
| 4. URL scheme | the table in `Surface`, English segments as the API's | Portuguese segments (`/busca`): another vocabulary to keep in step with the API and the tags |
| 5. Keycloak theme | `packages/infra/keycloak/theme/forum/login/` with `theme.properties`, `resources/css` and the FreeMarker overrides it needs; no build step | Keycloakify (React theme built into a jar: a Maven/Node step and a second dependency tree for two pages) |

- Nothing else in this change is hard to reverse

## Criteria

### S1: A student logs in and sees their nickname (P1)

The thinnest path through every layer: scaffold, Biome, Vitest, the generated client, PKCE login, `getMe`, a bare page.

**Acceptance Criteria**

1. WHEN an anonymous visitor opens the path `/posts/abc` of the dev server (port 5173) THEN the SPA SHALL redirect to the realm's authorization endpoint with `response_type=code`, `client_id=forum-web`, `code_challenge_method=S256` and a `redirect_uri` on the dev server's origin, and SHALL hold no client secret
   - the redirect carries the path asked, so after login the visitor lands on `/posts/abc`, not on `/`
2. WHEN Keycloak returns to the SPA with `code` and `state` THEN the SPA SHALL exchange them, remove both from the address bar without a new history entry, and show the nickname that `getMe` answers
   - user `student` → shows `student`; the address is `/posts/abc`, with no `?code=`
3. IF `getMe` answers 401, or the token cannot be renewed THEN the SPA SHALL clear the stored user and send the visitor to Keycloak once
   - a second 401 right after the new login → the error page of criterion 18, never a third redirect
4. WHILE the access token has less than 60 seconds left, the SPA SHALL renew it with the refresh token before the next API call
   - a test with a fake clock: at 29 s left a call waits for the new token; at 120 s left it does not
5. WHEN a hook of the generated client calls the API THEN the SPA SHALL send `Authorization: Bearer <access token>` and an error answer SHALL become a typed `ProblemDetail` (`status`, `code`, `detail`, `errors?`)
   - 400 `validation_failed` with `errors` → the error carries the list; a non-JSON 502 → `code` `unknown`, `status` 502
6. The system SHALL generate `src/api/generated` from `packages/api/openapi.json` with `pnpm generate`, one hook per `operationId`, and SHALL fail `pnpm check` when the spec has an operation without one
   - `getMe` → `useGetMe`; a spec with two equal `operationId` → the command fails
7. WHEN a developer runs `pnpm dev` THEN the app SHALL answer on port 5173 and send `/api` to the API on port 8080
   - `GET /api/v1/me` on port 5173 with the token → the API's answer; without it → 401
8. The system SHALL pass `pnpm check` (generate, `biome ci`, `tsc --noEmit`, `vitest run`, `vite build`) on a clean clone

### S2: The shell, the theme and the desktop (P1)

The design prototype's header, navigation and tokens, in light and dark, on a phone and on a wide window.

**Acceptance Criteria**

9. The system SHALL define the prototype's colours, fonts, borders and shadows once, as Tailwind theme tokens and shadcn variables, for both themes: light `bg #F0E6DC`, `surface #FFFFFF`, `ink #1A1A1B`, `muted #6E5A4E`, `primary #FF8F66`, `onPrimary #1A1A1B`; dark `bg #0D0907`, `surface #1A1A1B`, `ink #F0E6DC`, `muted #B8A99C`, `primary #FF9A6E`, `onPrimary #0D0907`; fonts Space Grotesk (500, 600) and Space Mono (400, 700)
   - no component writes a colour literal; a test fails when a `.tsx` file holds `#` followed by hex digits
10. WHEN the SPA opens for the first time THEN it SHALL use the theme of `prefers-color-scheme`; WHEN the user uses "Alternar tema claro e escuro" THEN the SPA SHALL switch at once and keep the choice in `localStorage` for the next visit
    - system dark, no choice → dark; choice light, system dark → light after a reload
11. WHEN a logged-in user opens any route THEN the SPA SHALL show the shell drawn in `.specs/features/web-foundation/captures/main-light.png` and `.specs/features/web-foundation/captures/main-dark.png` (structure: `captures/main.dc.html`): the "CT" mark and "Fórum", the theme button, the notifications button, and the navigation with five destinations (Início, Buscar, Criar post, Notificações, Perfil)
12. WHEN the user uses a navigation destination THEN the SPA SHALL go to `/`, `/search`, `/new`, `/notifications` or `/profile`, mark that destination `aria-current="page"` and show a page titled with its name and the text "Em construção"
    - Início is current on `/` only, never on `/posts/abc`
13. WHILE the window is at least 1024 px wide, the SPA SHALL not put the navigation at the bottom and SHALL not stretch text lines past 72 characters; at 390 px it SHALL match the shell of criterion 11
    - 389 px and 1023 px → the phone layout, no horizontal scroll; 1024 px → the wide one
14. WHEN the user opens `/profile` THEN the SPA SHALL show their nickname and roles from `getMe` and a button "Sair"; WHEN they use "Sair" THEN the SPA SHALL end the session at Keycloak and come back to the origin, where the login redirect of criterion 1 starts
15. The system SHALL keep every control at least 44 by 44 px and give every icon-only control an `aria-label`, as the prototype does
    - the theme button, notifications and the five destinations; an axe check on `/` and `/profile` finds no `critical` or `serious` violation

### S3: The error and permission pages (P1)

**Acceptance Criteria**

16. WHEN a logged-in user opens a path no route matches THEN the SPA SHALL show the page drawn in `.specs/features/web-foundation/captures/nao-encontrado-404-light.png` and `.specs/features/web-foundation/captures/nao-encontrado-404-dark.png` (structure: `captures/nao-encontrado.dc.html`, variant "Rota inexistente"): code `404`, title "Página não encontrada", the text "O endereço pode estar errado, ou o post foi apagado ou removido por quem o escreveu ou pela moderação.", the address asked, and the buttons "Voltar ao feed" and "Buscar um post"
17. WHEN a user without the role opens `/admin` (needs `ADMIN`) or `/moderation` (needs `MODERATOR` or `ADMIN`) THEN the SPA SHALL show the page in `.specs/features/web-foundation/captures/nao-encontrado-403-light.png` and `.specs/features/web-foundation/captures/nao-encontrado-403-dark.png` (structure: `captures/nao-encontrado.dc.html`, variant "Sem permissão"): code `403`, title "Sem permissão", the text of the prototype with the role named, "Conectado como @<nickname> · papel <ROLE>", and the buttons "Voltar ao feed", "Buscar um post" and "Entrar com outra conta"
    - STUDENT → `/admin` 403, `/moderation` 403; MODERATOR → `/moderation` opens, `/admin` 403; ADMIN → both open
18. IF a call answers anything but 2xx, other than the 401 of criterion 3 THEN the page that asked SHALL show an error state with the answer's `detail` (never a stack or the raw body) and a "Tentar novamente" button that repeats the call; WHEN it is used and the call succeeds THEN the page SHALL show its content
    - 429 `rate_limited` → shows its `detail`; network failure → "Sem conexão com o servidor." with the same button
19. WHILE a page waits for its first answer, it SHALL show a loading state, and an answer that is a list with no items SHALL show an empty state ("Nada por aqui.")
20. WHEN "Entrar com outra conta" is used THEN the SPA SHALL end the session at Keycloak and start the login again
21. WHEN the user uses "Voltar ao feed" or "Buscar um post" THEN the SPA SHALL go to `/` or `/search`
22. The system SHALL read the roles for criterion 17 only from `getMe`, never from the token's claims, so there is one source of truth

### S4: A body of text is shown safely (P2)

**Acceptance Criteria**

23. The system SHALL render a post or comment body as CommonMark with the GFM tables, strikethrough and automatic links, and SHALL render no HTML and no image
    - `<script>x</script>` outside code → shown as text; an image written as Markdown → the alt text linking to the address, no `<img>`
24. IF a link has a scheme other than `http`, `https` or `mailto` THEN the system SHALL show it as plain text, not as a link
    - `[a](javascript:alert(1))` → plain; an `https` address → link; a `mailto` address → link; a bare `ftp` address → plain
25. The system SHALL open every external link with `rel="noopener noreferrer nofollow ugc"` and `target="_blank"`, and SHALL show no preview, player or thumbnail of its content
26. WHEN a body holds a table of 100 rows THEN the SPA SHALL show it inside a box that scrolls sideways, and SHALL not widen the page

### S5: The login page of Keycloak (P1)

**Acceptance Criteria**

27. WHEN a visitor is sent to Keycloak THEN the realm SHALL show the login page drawn in `.specs/features/web-foundation/captures/login-light.png` and `.specs/features/web-foundation/captures/login-dark.png` (structure: `captures/login.dc.html`): the "CT" mark, "Entrar no fórum", "Use sua conta universitária para publicar, comentar e acompanhar as discussões.", the fields "Nome de usuário ou e-mail" and "Senha", the show-password button, "Lembrar-me", "Esqueceu a senha?", "Entrar", "Novo por aqui?" and "Registrar-se"
28. IF the username or the password is wrong THEN the page SHALL show "Nome de usuário ou senha inválida." as in `.specs/features/web-foundation/captures/login-erro-credenciais.png`; IF a field is empty on submit THEN it SHALL show "Informe o nome de usuário ou e-mail." or "Informe a senha." as in `.specs/features/web-foundation/captures/login-erro-campos-vazios.png`
29. WHEN "Registrar-se" is used THEN the page SHALL show the registration form, and a registration with an e-mail outside `@uni.edu.br` SHALL still be refused by the realm's profile validator
    - `a@gmail.com` → refused; `a@uni.edu.br` → accepted
30. WHEN "Esqueceu a senha?" is used THEN the realm SHALL ask for the e-mail and send the reset message (in dev it arrives in Mailpit, port 8025)
31. WHEN "Lembrar-me" is checked THEN the realm SHALL keep the session after the browser closes
32. The system SHALL show the page in light or dark by the same `prefers-color-scheme` rule as criterion 10, and SHALL not show the text "realm: forum" or the name of the realm
33. WHEN the dev stack starts from an empty volume THEN `forum-realm.json` SHALL import with `loginTheme` `forum`, `rememberMe` and `resetPasswordAllowed` true and `forum-web` with the post-logout address of the dev server (port 5173); `forum-realm.prod.json` SHALL carry the same flags and the production address
    - `KeycloakLoginTest` (the API's existing test) still passes with the changed realm

### S6: CI and the way to work in it (P2)

**Acceptance Criteria**

34. WHEN a push or pull request runs CI THEN a `web` job SHALL run `pnpm install --frozen-lockfile` and `pnpm check` in `packages/web` with Node 22.22 or later, and SHALL fail on a stale lockfile
35. The system SHALL document the commands, the conventions and the gotchas of `packages/web` in `packages/web/CLAUDE.md`, link it from the root `CLAUDE.md` and `README.md`, and update ROADMAP Fase 4
    - an unknown folder in `src` is rejected by a test that lists the allowed top-level folders

## Out of scope

| Excluded | Why |
| --- | --- |
| Feed, post, comments, votes, search, create post, notifications, profile editing, moderation and admin screens | each is a plan bound to its prototype screen (AD-068); here they exist as routes with "Em construção" |
| Installing `nuqs`, `react-hook-form` and `@hookform/resolvers` | no screen uses them yet; the first plan that does adds them (AD-067) |
| Attachments, EXIF removal, LGPD screens | later plans (ROADMAP Fase 4) |
| Packaging the Keycloak theme in the production deploy, Caddy, the Docker image | deploy is Fase 4 (decided at its start); the theme folder and the prod realm file are ready for it |
| A CORS rule on the API | dev goes through the Vite proxy; production is one origin behind Caddy |
| Internationalisation | the product is Portuguese (pt-BR) only; strings sit in the code until a second language is asked |
| End-to-end browser tests in CI | the build uses a browser by hand at 390 px and 1280 px; a Playwright suite is its own decision |
| Content Security Policy headers | they belong to the proxy that serves the SPA (Fase 4) |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Desktop layout | not drawn by the prototype: navigation moves out of the bottom and text lines are bounded (criterion 13); the builder chooses the rest from the tokens | user chose "Layout responsivo de desktop" | y |
| Generated code | not committed | the spec is the committed truth; fewer noisy diffs | n |
| Token storage | `sessionStorage` | one tab keeps the login across reloads; closing the browser ends it | n |
| URL language | English segments | same vocabulary as the API | n |
| Keycloak theme | CSS plus FreeMarker overrides, no Keycloakify | no new build chain | n |
| Pages of later plans | real routes with "Em construção" | user chose it | y |
| Node and pnpm | Node >= 22.22 (React Router 8), pnpm 12 | engines field and `.nvmrc` | n |
| Theme toggle | the prototype's control in the header; keeps the choice in `localStorage` | the prototype draws it on every screen | n |
| Language of UI texts | Portuguese, copied from the prototype | the prototype is in pt-BR | y |

**Open questions:** none - all resolved or logged above. The renders were made on 2026-12-07 by `captures/render.mjs` (Chromium headless shell, 390x844, scale 2, Google fonts loaded), which runs each artboard's `renderVals()` and expands its template; they may differ from claude.ai in small ways.

## Differences from the source

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| strip "Protótipo · simular: Rota inexistente / Sem permissão" on the 404/403 screen | nothing; the two variants are real routes | y - AD-068 |
| note "Autenticação via Keycloak · realm: forum" on the login screen | nothing | y - AD-068 |
| only a 390x844 layout | the same layout under 1024 px and a desktop layout from 1024 px (criterion 13) | y - AD-068 |
| "Lembrar-me" and "Esqueceu a senha?" on a realm that does not enable them | the realm enables `rememberMe` and `resetPasswordAllowed` | y - AD-068 |

## Sources

- ![Feed, light](captures/main-light.png) ![Feed, dark](captures/main-dark.png) - binding - the shell: header and navigation
- ![Login, light](captures/login-light.png) ![Login, dark](captures/login-dark.png) ![Wrong credentials](captures/login-erro-credenciais.png) ![Empty fields](captures/login-erro-campos-vazios.png) - binding - the Keycloak login page and its two error states
- ![404, light](captures/nao-encontrado-404-light.png) ![404, dark](captures/nao-encontrado-404-dark.png) ![403, light](captures/nao-encontrado-403-light.png) ![403, dark](captures/nao-encontrado-403-dark.png) - binding - the 404 and the 403 pages (the prototype's "simular" strip is not shipped, AD-068)
- Design prototype "Fórum universitário — protótipo de design", https://claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA, version `1796559159-adc6`, read 2026-12-07 - binding - tokens, shell, 404/403 and login (the other seven screens bind later plans)
- ROADMAP.md Fase 4 and AD-002, AD-039, AD-040, AD-042, AD-064, AD-065, AD-066 - binding - what the client must obey
- `packages/api/openapi.json` (OpenAPI 3.1, 31 paths) - binding - the client's contract
