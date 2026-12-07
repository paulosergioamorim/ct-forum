# CLAUDE.md (packages/web)

Web-only guidance: React 19 + Vite SPA (stack and its limits in AD-067, design source in AD-068). The monorepo context and the local stack are in the root `CLAUDE.md`.

## Commands

Run from `packages/web` (Node >= 22.22, pnpm):

| Task                                                          | Command                           |
| ------------------------------------------------------------- | --------------------------------- |
| Dev server (port 5173, `/api` proxied to 8080)                | `pnpm dev`                        |
| Everything CI runs: generate, `biome ci`, `tsc`, tests, build | `pnpm check`                      |
| Regenerate the API client from `../api/openapi.json`          | `pnpm generate`                   |
| Format and fix lint                                           | `pnpm exec biome check --write .` |

`src/api/generated` is not committed; never edit it. Use the hooks by `operationId` (`useGetMe`).

## Rules

- **No `useEffect` without the user's approval.** Do not write one, and do not add one "just for now". When you believe one is unavoidable, stop and ask, with: (1) what it synchronizes with outside React, (2) why none of the alternatives below works, (3) what breaks if it is not used. Only after the user agrees, write it, with a comment citing that approval.
  - Derive values during render; never copy props or state into state.
  - Reactions to a user action go in the event handler.
  - Server data goes through the generated TanStack Query hooks, not fetch-in-effect.
  - Redirects and data checks that belong to a route go in the router (`loader`, `redirect`), not an effect.
  - Reset state with a `key`, not an effect.
  - Subscribing to an external store uses `useSyncExternalStore`.
- Rules that change an outcome (access by role, token renewal, what Markdown may link) live in plain modules under `src/lib`, tested without a browser; components only call them.
- No colour literals in `.tsx`; use the theme tokens.
- Read roles only from `getMe`, never from token claims.
- Pages are loaded on demand: a route uses `lazy: () => import(...)`, never a static import of a page (layouts like `AppShell` and guards may be static).
