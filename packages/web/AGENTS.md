# AGENTS.md (packages/web)

Web-only guidance: React 19 + Vite SPA (stack and its limits in AD-067, design source in AD-068, its look in AD-102). The monorepo context is in the root `AGENTS.md` and the local stack in `packages/infra/AGENTS.md`.

## Commands

Run from `packages/web` (Node >= 22.22, pnpm):

| Task                                                          | Command                           |
| ------------------------------------------------------------- | --------------------------------- |
| Dev server (port 5173; calls the API at `VITE_BACKEND_URL`)   | `pnpm dev`                        |
| Everything CI runs: generate, `biome ci`, `tsc`, tests, build | `pnpm check`                      |
| Regenerate the API client from `../api/openapi.json`          | `pnpm generate`                   |
| Format and fix lint                                           | `pnpm exec biome check --write .` |

`src/api/generated` is not committed; never edit it. Use the hooks by `operationId` (`useGetMe`).

## Environment

Typed and validated in `src/lib/env.ts` (zod/mini); read variables only through `env`, never `import.meta.env`. Vite fixes them when `vite build` runs, so a production build needs both set in its environment (dev values are in `.env.development`):

- `VITE_OIDC_AUTHORITY`: the Keycloak realm URL.
- `VITE_BACKEND_URL`: where the API is, host only (no `/api`, a trailing slash is dropped), `http://localhost:8080` in dev. There is no dev proxy (AD-075): the API must allow the SPA's origin in `FORUM_CORS_ALLOWED_ORIGINS` (`bootRun` sets `http://localhost:5173`).

## Rules

- **No `useEffect` without the user's approval.** Do not write one, and do not add one "just for now". When you believe one is unavoidable, stop and ask, with: (1) what it synchronizes with outside React, (2) why none of the alternatives below works, (3) what breaks if it is not used. Only after the user agrees, write it, with a comment citing that approval.
  - Derive values during render; never copy props or state into state.
  - Reactions to a user action go in the event handler.
  - Server data goes through the generated TanStack Query hooks, not fetch-in-effect.
  - Redirects and data checks that belong to a route go in the router (`loader`, `redirect`), not an effect.
  - Reset state with a `key`, not an effect.
  - Subscribing to an external store uses `useSyncExternalStore`.
- **A form uses React Hook Form with `zodResolver`, over a schema Kubb generated** (AD-081). Take the schema from `src/api/generated/zod` (`createPostRequestSchema`, ...) and derive the form's with `z.extend` or `z.pick` (`zod/mini`); never write a bound (`minLength`, `maxLength`, `uuid`, an enum) in a form or in a rule module, and never keep field values in `useState`. When the API has no schema for a field, change the OpenAPI spec and run `pnpm generate`, not the form. The sentence a user reads for a refused field is pt-BR, given per field to `sentencesOf` (`src/lib/formMessages.ts`), and takes its numbers from the issue (`issue.maximum`), not from a copy.
- **A screen tells the user an outcome only through `notify` of `src/lib/notify.ts`** (AD-082): `notify.success(sentence)` or `notify.error(sentence)`, shown by the one `Toaster` in `AppShell`. Never import `sonner` or call `toast` elsewhere (a test fails on it). Every refusal of the server and every action that finishes is a toast; only a sentence about one input stays under that input, and the load error of a screen stays in place (`QueryState`).
- Rules that change an outcome (access by role, token renewal, what Markdown may link) live in plain modules (in the feature that owns the domain, or `src/lib` when shared), tested without a browser; components only call them.
- No colour literals in `.tsx`; use the theme tokens.
- **The look is GitHub's** (AD-102). A box, a list, a field, a chip, a badge, the title bar of a screen take their classes from `src/components/ui/styles.ts`; a row of tabs or filters is `Tabs` or `FilterRow` (`ChoiceBar.tsx`); a dialog is `Modal`. `dense:` is the size of a control for a mouse from 768 px; without it a control keeps 44 px.
- **Movement comes from `motion/react`, with the timings of `src/lib/motion.ts`**, never an effect. What leaves the page animates inside an `AnimatePresence`, so it stays in the DOM for a moment: a test waits for it to go (`waitFor`), and the focus goes back to the opener of a `Modal` in `onExitComplete`, because the page is inert until then. `AppShell` sets `reducedMotion="user"` for all of it.
- Read roles only from `getMe`, never from token claims.
- **A page opens with its data** (AD-103): pages are static imports, and a route's `loader` in `src/loaders.ts` reads what the first screen needs into the query cache with `preload` / `preloadList` (`src/lib/preload.ts`), so the page's own hook finds it. A loader never fails and stands down until `signedIn()`; it waits only for the first screen and starts the rest. A list hook exposes its `xxxQueryOptions` so the loader fills the same cache entry. No `lazy` and no fetch-in-effect for a route.
- **A feature that touches screens, forms or anything visual is validated by a subagent using the Playwright MCP before it is called delivered.** After the last build commit, with the stack up (compose, API, `pnpm dev`), start a fresh subagent (never the author) and give it the criteria of the feature and the captures it binds, with the app's URL and the dev users (`student`, `moderator`, `admin`, password = username). It uses the Playwright MCP tools (not unit tests, not a script of yours) to do what each criterion says as a user would, at each capture's size, and reports pass or fail per criterion with evidence. Fix what fails and have it check again; its report goes in the feature's `review.md`. If the Playwright MCP is not available in the session, say so and ask the user; do not replace it silently with another tool.

## Layout

`src` has only these folders (a test fails on another; AD-074): `api` (the fetch client and, ignored, `generated`), `components` (shared UI; `ui` is shadcn plus generic pieces), `features` (one folder per domain: its components, hooks, plain rules and tests, and an `index.ts` that is the only door), `hooks` (shared hooks), `layouts` (shell and full-screen frames), `lib` (shared plain rules, tested without a browser), `pages` (one thin file per route; its data is read by the route's loader in `src/loaders.ts`). Imports across folders use the `@/` alias (`src/`).

Who may import whom is enforced by `fallow architecture` (config `.fallowrc.json`, part of `pnpm check`): a feature reaches another only through `@/features/<name>` (its `index.ts`), `components`, `hooks`, `lib` and `api` import no feature or layout, and import cycles fail (tests are exempt from the boundary rule so they can mock a module's internals). A new feature folder needs its `features/<name>` rules added to `.fallowrc.json`. Put code where its domain is; shared folders hold only what two or more features use.

## Gotchas

- Kubb 5 packages are `kubb`, `@kubb/adapter-oas`, `@kubb/plugin-fetch`, `@kubb/plugin-react-query`, `@kubb/plugin-ts`, `@kubb/plugin-zod` (`mini: true`); `plugin-oas` and `plugin-client` are the old v4 names. `kubb-lock.json` is ignored: committing it makes a clean clone skip the generation.
- The `queryClient` of `src/lib/queryClient.ts` keeps data fresh for 10 s (AD-104), so a page that opens after its loader does not ask again; a test that needs stale data builds its own `QueryClient`. The Query Devtools show only in `pnpm dev` (the production build drops them): their button waits tucked in the bottom-right corner and slides out under the pointer (`index.css`).
- The generated client builds a `Request`, so `baseURL` must be absolute (`window.location.origin`).
- The API accepts only tokens whose `aud` has `forum-api` (AD-065). A Keycloak volume created before that has no mapper on `forum-web`: every call is 401 until `down -v` or the mapper is added in the console.
- jsdom has no `matchMedia`; `src/test-setup.ts` stubs it. A test that reads files declares `// @vitest-environment node`.
- Biome needs `css.parser.tailwindDirectives`; pnpm refuses to build `es5-ext` (denied in `pnpm-workspace.yaml`).
- The Keycloak login theme is in `packages/infra/keycloak/theme/forum`, not here.
