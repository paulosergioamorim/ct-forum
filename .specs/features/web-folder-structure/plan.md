# Web folder structure

**Approved**: 2026-12-07 - user: "ok"
**Settled mid-build:** user: "pnpm add --save-dev fallow instale também o fallow para ter code intelligence no frontend" (done before S1); user: "crie um env.ts tipado com as variáveis de ambiente necessárias validação com zod/mini" (`src/lib/env.ts`, outside the criteria)
**Review:** sent at 3a8ff30
**Fix pass:** done - CLAUDE.md rule no longer says rules live only in `src/lib`; AD-074 records flat feature folders and `Forbidden` in `features/auth`; `structure.test.ts` now fails when a feature folder has no rule in `.fallowrc.json`. Kept as is: tests exempt from the boundary rule (they mock internals; reason in CLAUDE.md), and features allowed to import each other (cycles are the limit).

## Problem

`packages/web/src` is organised by file kind, not by domain. `components/` holds 25 files mixing
generic UI (`Loading`, `ConfirmDialog`) with domain UI (`VoteBox`, `ReportSheet`, `CommentItem`);
`lib/` holds 50 files of rules from every domain; `api/` holds one file per domain. A change to
votes touches `api/votes.ts`, `lib/voteAction.ts`, `lib/voteCache.ts` and `components/VoteBox.tsx`,
four places with nothing marking them as one thing, and nothing stops a file from importing any
other. The user: "a estrutura de arquivos do frontend está ruim". The reference repo
(WebDevSimplified/react-folder-structure, `advanced`) writes no rules; its layout is `features/<name>/{components,hooks,services,context,index}` beside shared `components/ui`, `hooks`, `lib`, `layouts`, `pages`.

After this ships, everything about one domain lives in one `features/<name>/` folder whose
`index.ts` is the only door other code uses, and the build fails when a file reaches into another
feature's internals. Behaviour and screens do not change.

## Shape

Reuses the files that exist (moved with `git mv`, tests beside them); no module is rewritten. The
rules that change an outcome stay plain modules tested without a browser (CLAUDE.md); the new rule
(who may import whom) runs in `fallow architecture` and in `src/structure.test.ts`, both in `pnpm check`.

1. `src/` top level -> only `api`, `components`, `features`, `hooks`, `layouts`, `lib`, `pages` (+ `main.tsx`, `router.tsx`, `index.css`, `test-setup.ts`) (`structure.test.ts`, exists)
2. `features/<name>/` (new) -> `components/`, `hooks/`, `lib/` (plain rules and their tests), `api/` (hooks over the generated client), `index.ts` (public API)
3. a feature, page or layout -> imports another feature only through `@/features/<name>` (`index.ts`); `components/ui`, `hooks` and `lib` import no feature
4. `pages/` (exists) -> thin: compose features and layouts, one per route, still `lazy`
5. `fallow architecture` (new) -> fails the build on a cycle or a boundary breach

```mermaid
flowchart TD
    top["`src/` top level (door 4)"] --> pages
    pages --> feat["`features/<name>/` (door 4)"]
    feat -->|"via index.ts only (door 2)"| feat
    feat --> shared["components/ui, hooks, lib"]
    fallow["`fallow architecture` (door 3)"] -.checks.-> feat
```

Target (the builder places each file by this table; where a file has two homes the one with the
import that forces it wins, and fallow's cycle check is the judge):

| Folder | Holds |
| --- | --- |
| `features/auth` | RequireLogin, RoleGuard, oidc, oidcSettings, session, access, returnTo, tokenSource |
| `features/theme` | ThemeToggle, theme, themeStore |
| `features/votes` | VoteBox, voteAction, voteCache, api/votes |
| `features/feed` | PostCard, feedParams, api/feed |
| `features/comments` | CommentComposer, CommentItem, commentCache, commentForm, commentTree, api/comments, sendComment |
| `features/edits` | Editors, OwnerMenu, editCache, editRules, api/edits |
| `features/reports` | ReportSheet, reportForm |
| `features/new-post` | newPostForm, metadataStrip, uploadQueue, api/uploadAttachment |
| `components/ui` | button, ConfirmDialog, OptionsMenu, Loading, QueryState, Markdown, icons |
| `layouts` | AppShell, StandalonePage, ProblemScreen |
| `hooks` | useNearEnd |
| `lib` | cn, relativeTime, problem, markdownLinks, reauthGuard |
| `api` | client, generated (as today) |
| `pages` | Feed, PostPage, NewPostPage, Profile, NotFound, Placeholder (Forbidden moved to `features/auth`, AD-074) |

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | none; no term changes meaning |
| stored data | nothing to migrate |
| readers | every import path in `src` and in the tests; `packages/web/CLAUDE.md` "Layout"; `structure.test.ts` allowed folders |

Data: none - code layout only, no stored entity is touched.

## Surface

None - nothing consumed outside.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| Alias `@/` | `"paths": {"@/*": ["./src/*"]}` in `tsconfig.json`, `resolve.alias` in `vite.config.ts`; imports across folders are `@/lib/cn`, `@/features/votes` | relative `../../../lib/cn`: depth changes with every move and every move rewrites it |
| Feature public API | `features/<name>/index.ts` re-exports what others use; others never import `@/features/<name>/components/...` | importing files directly: no boundary a tool can check |
| New dependency | `fallow` in `devDependencies` (3.54.0), `fallow architecture` in `pnpm check` | `dependency-cruiser` or a hand-written test: user asked for fallow |
| Folder layout | the table in Shape; AD-074 supersedes the "Layout" paragraph of `packages/web/CLAUDE.md` | keep file-kind folders: the problem |

- Nothing else in this change is hard to reverse

## Criteria

### S1: the rules exist and the shared code is placed (P1)

The alias, the boundary checks and the shared folders (`components/ui`, `layouts`, `hooks`, `lib`) are in place, and the build is green.

**Acceptance Criteria**

1. The system SHALL resolve `@/` to `src/` in the type checker, Vite and Vitest
   - `import { cn } from '@/lib/cn'` compiles, bundles and runs in a test → passes
2. The system SHALL have `fallow` in `devDependencies` and run `fallow architecture` as part of `pnpm check`
3. IF a file under `features/<a>/` imports a path inside `features/<b>/` other than `index.ts` THEN `pnpm check` SHALL fail
   - `@/features/votes` → passes; `@/features/votes/components/VoteBox` → fails
4. IF a file under `components/ui`, `hooks` or `lib` imports from `features`, `layouts` or `pages` THEN `pnpm check` SHALL fail
5. IF two features import each other, directly or through a third THEN `pnpm check` SHALL fail
6. The system SHALL allow in `src` only the folders `api`, `components`, `features`, `hooks`, `layouts`, `lib`, `pages` (`structure.test.ts`)
7. The system SHALL hold `Loading`, `QueryState`, `ConfirmDialog`, `OptionsMenu`, `Markdown`, `icons` and `button` under `components/ui`, `AppShell`, `StandalonePage` and `ProblemScreen` under `layouts`, `useNearEnd` under `hooks`, with their tests beside them
8. The system SHALL record the layout as AD-074 in `.specs/STATE.md` and rewrite "Layout" in `packages/web/CLAUDE.md` to match

### S2: auth (P1)

(`features/theme` moved into S1 because fallow needs one feature folder to exist.)

9. The system SHALL hold the files of `features/auth` and `features/theme` (Shape table) under those folders, each with an `index.ts`, and nothing outside imports their internals
10. WHEN `pnpm check` runs THEN it SHALL pass with the same tests, none removed or weakened

### S3: votes, feed, edits, reports, comments (P1)

(`features/comments` moved here from S4: its `CommentItem` imports the four others, so the boundary check cannot pass without it.)

11. The system SHALL hold the files of `features/votes`, `features/feed`, `features/edits` and `features/reports` under those folders, each with an `index.ts`
12. WHEN `pnpm check` runs THEN it SHALL pass with the same tests, none removed or weakened

### S4: new-post, pages (P1)

13. The system SHALL hold the files of `features/comments` (S3) and `features/new-post` under those folders, each with an `index.ts`
14. The system SHALL leave under `pages/` only one file per route (plus `Placeholder`) and their tests, each still loaded with `lazy: () => import(...)`
15. The system SHALL leave `src/lib` with no file named after a single feature's domain
16. WHEN `pnpm check` runs THEN it SHALL pass with the same tests, none removed or weakened, and `fallow architecture` SHALL report no cycle and no breach
17. WHEN a user opens the feed, a post, the new-post form, the profile and an unknown URL THEN the system SHALL behave as before this change (no visual or behavioural difference)

## Out of scope

| Excluded | Why |
| --- | --- |
| Dead-code and duplication checks of fallow in CI | user: "Também no pnpm check, só fronteiras" |
| `components/form`, `context`, `utils`, `services`, `data` folders of the reference | the code has nothing of that kind today; added when a feature first needs one |
| Splitting or rewriting any file | a move, not a refactor; behaviour must not change |
| Playwright validation of screens | no screen changes; criterion 17 is covered by the unchanged tests plus one manual pass of the routes |
| `packages/api`, `packages/infra` | not frontend |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Feature internals use `components/`, `api/`, `lib/` subfolders, flat when a feature has few files | subfolder only where a feature has more than ~3 files of that kind | the reference does it that way; no empty ceremony | n |
| `reauthGuard` goes to shared `lib`, not `features/auth` | shared | `api/client` imports it and shared code must not import a feature | n |
| pnpm asks approval for the `fallow` post-install `skills` step | not approved; `fallow` works without it | not needed to run the analysis | n |
| Barrels | `index.ts` per feature | user: "Sim, index.ts por feature" | y |
| Alias | `@/` | user: "Sim, alias `@/`" | y |
| Fallow scope | boundaries only in `pnpm check` | user: "Também no pnpm check, só fronteiras" | y |
| Execution | tlc-spec-lean, committed slices, mapping as proposed | user: "Seguir com o mapeamento acima" | y |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source (no screen source; the reference repo is a layout reference, and its rules are inferred).

## Sources

- https://github.com/WebDevSimplified/react-folder-structure, folder `advanced/src` - binding for the layout - read 2026-12-07; it states no rules, so the import rules above are this plan's, not the repo's
