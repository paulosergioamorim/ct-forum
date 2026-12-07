# Review: web-folder-structure

Range: commits after ad555bd up to a636e68. Uncommitted: only `.playwright-mcp/` (untracked, my browser logs).

## Verdict

Passes, with small findings and no blocker. Everything the request and the plan ask for is built and works. The mapping, alias, barrels, fallow and env.ts are all there, `pnpm check` is green (39 files, 290 tests, build ok), and the routes behave as before.

## What I did

- Ran `pnpm check` in `packages/web`: green.
- Mutation tests of the fallow rules in a throwaway copy of `packages/web`, in the scratchpad directory, so the repository is untouched:
  - Deep import `@/features/votes/VoteBox` from `features/feed`: fails with a boundary violation (criterion 3).
  - `lib/cn.ts` and `hooks/useNearEnd.ts` importing `@/features/votes`: both fail with a boundary violation. `lib/cn.ts` also fails with a cycle (criterion 4).
  - `components/ui/Loading.tsx` importing `@/layouts/AppShell`: fails (criterion 4).
  - `votes/voteCache.ts` importing `@/features/feed`: fails with a cycle through the barrels (criterion 5).
  - Every rule would therefore catch its own breach. The clean tree reports no issues.
- Tests: I diffed every test file against ad555bd. Apart from `env.test.ts` (new), only import and mock paths changed, plus the `structure.test.ts` folder list. No test was removed or weakened (39 test files before, 40 now). `structure.test.ts` would fail if `src` had a folder outside the list (criterion 6).
- Browser (app already logged in as `student`; no data changed, no stubs needed): `/` renders the feed with categories, sort buttons, vote boxes and counts. `/posts/<id>` renders with no console errors. `/new` renders the form. `/profile` and `/nope` render (not found: "Página não encontrada"). `/admin` as student shows the 403 screen with its three actions. There are no design captures, so I compared nothing visually. I only checked that the routes load and behave as before (criterion 17).
- Request, sentence by sentence:
  - Restructure the frontend based on the `advanced` layout: `features/<name>/index.ts`, `components/ui`, `hooks`, `lib`, `layouts`, thin `pages`, as in the plan table.
  - Install fallow: `fallow` is in `devDependencies` (3.54.0) and `fallow architecture` is in `pnpm check`.
  - Typed `env.ts` validated with `zod/mini`: `src/lib/env.ts` uses `zod/mini`. It is used by `features/auth/oidc.ts` and is the only `import.meta.env` reader. Its seven tests cover missing, empty, not-a-URL and extra variables, and check that `.env.development` satisfies the schema. Each would fail if the rule were wrong. `vite.config.ts` sets the test env.
- Criteria 1-17: criteria 1-2 and 6-16 are met. Criteria 3-5 are met through fallow, with the caveats below. Criterion 8 is met with caveat 4. AD-074 is recorded and the "Layout" section of CLAUDE.md is rewritten. Criterion 14: each page is still `lazy`. Criterion 15: `lib` holds only `cn`, `env`, `markdownLinks`, `problem`, `reauthGuard` and `relativeTime`.

## Problems found

1. **Medium, wrong guidance left in CLAUDE.md.**
   - `packages/web/CLAUDE.md` Rules still says "Rules that change an outcome ... live in plain modules under `src/lib`". After this change those rules live in `features/<name>/`, which contradicts the new Layout section.
   - Fix: say "plain modules in the feature folder (or `src/lib` when shared)".

2. **Low, a feature folder is flat where the plan assumed subfolders.**
   - Plan Shape item 2 and the assumption "subfolder where a feature has more than ~3 files of that kind" expected `components/`, `lib/`, `api/` inside big features.
   - `features/auth` (16 files) and `features/comments` (13 files) are flat. The data hooks are named `votes.ts`, `feed.ts`, `comments.ts`, `edits.ts` instead of living in `api/`.
   - The plan itself marks this assumption as unconfirmed, and CLAUDE.md does not describe the flat form. Either split them, or record the flat choice in AD-074.

3. **Low, an undocumented departure from the plan table.**
   - The table puts `Forbidden` in `pages`. It was moved to `features/auth/Forbidden.tsx` because `RoleGuard` renders it, which is not a route. This is reasonable, and a page importing it from the barrel is not needed, but neither the plan nor AD-074 records it.

4. **Low, the boundary rules are weaker than their wording.**
   - Tests are exempt from `boundary-violation` (documented in CLAUDE.md). Criterion 3 says "a file", and `PostPage.test.tsx` and `router.test.tsx` do mock `@/features/comments/comments`, `.../sendComment` and `@/features/votes/votes`. A deep import in a test is not caught.
   - `.fallowrc.json` lets every feature import every other feature (all-to-all allow lists). Only the cycle check limits feature-to-feature coupling. This matches the plan (cycles only), but a new feature must be added by hand to every list. CLAUDE.md says so, but nothing checks it.
   - Boundaries are checked only by fallow, with no vitest test. `structure.test.ts` covers only the top-level folders. That is acceptable under the plan, but if fallow's config silently stopped matching (for example `autoDiscover` finding nothing), nothing else would notice.
   - Fallow prints a warning that it skips the hidden directory `src/api/generated/.kubb`. This is harmless because the directory is generated and ignored.

5. **Info, `.fallowrc.json` is not listed in the plan** but is documented in CLAUDE.md. The `.fallow/` cache has its own `.gitignore`, so it is not tracked.

## Not verified

- Visual comparison: there are no captures and the plan excludes Playwright validation, so I did not exercise votes, comments, editing, reporting or uploads in the browser. Their unit tests pass unchanged.
- The CLAUDE.md rule that a visual feature needs a Playwright subagent review is not required here, since the plan says no screen changes.
