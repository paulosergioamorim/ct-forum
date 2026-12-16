# Web redesign (GitHub look, three columns, motion)

**Approved**: 2026-12-15 - user: "Aprovado, pode começar a implementar o plano todo"
**Settled mid-build:** none
**Review:** sent at 87a8fa5
**Fix pass:** done - a failed next page keeps the list (`firstPageOf`); the last case of the queue fades out; the focus returns after "Descartar este post?"; exits only fade, and the upload bar stands still, under reduced motion; darker hover of the primary button; the nickname fits at 320 px; a page opens at its top; tests wait for the focus

## Problem

The SPA looks brutalist: hard black borders, offset shadows, a yellow highlight, orange and beige, Space Grotesk and Space Mono (AD-068, AD-069). The owner finds it unpleasant and too simple. On a wide screen the shell is a left rail and one 72ch column, so the rest of the window is empty and there is no place for anything beside the posts. State changes are abrupt: `button, a { transition: none }`, items appear and vanish with no movement, and only the toasts (Sonner) animate. The request gives no capture; "parecido com o github" is the reference for the look.

When this ships, a student on a desktop sees a GitHub-like app: navigation on the left, posts in the wide middle, a right column with their own profile card, light and dark. Lists, tabs, votes, menus, dialogs and route changes move smoothly, and none of it moves for someone who asked for reduced motion. The API is untouched.

## Shape

Reuses the existing screens, features, hooks, `notify`/Sonner and generated client, and changes how they look: tokens in `src/index.css`, the shell in `AppShell`, then each screen's markup and classes. Rules that change an outcome stay where they are (access in `features/auth`, feed params in `features/feed`); the only new rule is which column set the shell shows at a width, which is CSS, and a plain function for the right column's content (`about` shown or not), tested without a browser.

1. A request for any route -> `AppShell` (exists) - draws the three regions at the viewport's width: navigation, `<main>` with the `Outlet`, and the right column
2. `AppShell` (exists) -> `ProfileCard` (new) - reads `getMe` (exists) and shows photo, `@nickname` and `about`, with a link to `/profile`
3. `AppShell` (exists) -> `MotionConfig` (door 1) - `reducedMotion="user"` set once, so every `motion` component obeys the setting
4. Each page (exists) -> `components/ui` (exists) - the shared pieces (`button`, `Avatar`, `OptionsMenu`, `ConfirmDialog`, `Toaster`, `QueryState`) carry the new look, so a page changes by its own markup only
5. Lists and tabs -> `motion` (door 1) - enter and exit of items, a shared indicator under the active tab, vote count, menus and dialogs
6. Keycloak login page -> `forum.css` (exists) - same tokens' values as the SPA

```mermaid
flowchart LR
    R["route (exists)"] --> S["AppShell (exists)"]
    S --> P["ProfileCard (new)"]
    P -->|getMe| API["API (exists, unchanged)"]
    S --> MR["MotionConfig (door 1)"]
    S --> U["components/ui (exists)"]
    U --> MO["motion (door 1)"]
    MR -.reducedMotion.-> MO
    K["forum.css (exists)"] -.same values.-> S
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | none; the same screens, routes, roles and sentences |
| stored data | nothing to migrate; the theme choice in `features/theme` keeps its key |
| readers | every screen and the Keycloak login page show the new look; `tokens.test.ts` changes with the tokens and fonts it asserts |

Data: none - presentation only, the API and its `openapi.json` do not change.

## Surface

None - nothing consumed outside (no route, no request, no response changes).

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. New dependency | `"motion": "^15.0.2"`, imported only as `motion/react` (15.0.3 was 13 minutes old at install, under the age pnpm asks of a release) | `react-spring` 10: physics API with no layout or exit animation, heavier to write; `@formkit/auto-animate` 0.11: one line per list but no control of exit, layout or reduced motion; CSS only: cannot animate an item leaving the DOM or a layout change |

- Tokens keep the shadcn names (`--background`, `--card`, `--primary`, ...), so `bg-card` and friends keep working; `--highlight` goes away with the screens that used it, and `--cat-*` become the tints of the category labels
- Nothing else in this change is hard to reverse

## Criteria

### S1: The shell, the tokens and the right column (P1)

A user opens `/` and sees the GitHub-like shell at every width, with the profile card on a wide screen.

**Acceptance Criteria**

1. The system SHALL define the Primer neutral palette and a blue accent as CSS variables in `src/index.css`, for `:root` and `.dark`, and the font stack as `system-ui` based; no hex literal appears in a `.tsx` file
   - `tokens.test.ts` asserts the new values; the old orange and Space fonts are gone from it
2. WHILE the viewport is 1280 px or wider the system SHALL show three columns: navigation, content, right column
   - 1279 px → no right column; 1280 px → right column
3. WHILE the viewport is from 768 to 1279 px the system SHALL show the navigation with icons only (each with its accessible name) and the content, with no right column
4. WHILE the viewport is under 768 px the system SHALL show the bottom tab bar and no side navigation, and a route with `handle.ownChrome` or `handle.ownHeader` keeps hiding the shell's bars as today
5. WHEN a user clicks a navigation item (Início, Buscar, Notificações, Perfil) THEN the system SHALL go to its route and mark that item as current (`aria-current="page"`), with the marker sliding to it
6. WHEN a user clicks "Criar post" THEN the system SHALL go to `/new`
7. WHILE `getMe` has answered the right column SHALL show the viewer's photo (their initial without one), `@nickname` and `about` when it is not empty
   - `about` null or blank → no line for it; photo absent → the initial
8. WHEN a user clicks the profile card THEN the system SHALL go to `/profile`
9. WHILE `getMe` is loading or has failed the right column SHALL show nothing that looks like a profile (no `@undefined`)
10. WHEN a user clicks the theme toggle THEN the system SHALL switch between light and dark and keep the choice as today
11. WHEN a user clicks the bell with N > 0 unread THEN the system SHALL go to `/notifications`, and the bell SHALL name the count ("Notificações, N não lidas")
12. The system SHALL give a keyboard focus ring in the accent colour on every link and button, and a visible selection and scrollbar themed from the tokens
13. WHEN the user has `prefers-reduced-motion: reduce` THEN the system SHALL animate nothing that moves (opacity only, or nothing)
14. WHEN a Sonner toast shows (a success, an error) THEN the system SHALL draw it with the new tokens, bottom right from 768 px and above the tab bar under it, and SHALL keep `notify` as the only way to raise one (AD-082) and its popover layer (AD-084)

### S2: Feed (P1)

The Feed is a GitHub-like list of posts that moves smoothly.

**Acceptance Criteria**

15. WHEN a user opens `/` THEN the system SHALL list the posts as rows of a bordered list: author photo and `@nickname`, age, category, title, preview (3 lines at most), score, comment count, attachments
16. WHEN a user chooses a category or an order (Novos, Top, ...) THEN the system SHALL update `?cat=` and `?sort=` as today, and a shared indicator SHALL slide to the chosen one
17. WHEN the list changes (another order, a next page) THEN the system SHALL animate the items in; a first load SHALL not stagger more than 8 items and SHALL not delay any of them more than 240 ms
18. WHEN a user votes on a post THEN the system SHALL show the new score and the voted state as today, with the number changing by a short animation and no layout jump
19. IF the list is empty THEN the system SHALL show "Nada por aqui." and "Comece a conversa." as today, in the new look
20. IF a next page fails THEN the system SHALL show "Não foi possível carregar mais posts." with "Tentar novamente", as today

### S3: Post and comments (P1)

**Acceptance Criteria**

21. WHEN a user opens `/posts/:id` THEN the system SHALL show the post and its comments in the new look, with the shell's three columns, and nothing in the post, the comment tree or the composer changes in what it does
22. WHEN a user sends a comment THEN the system SHALL show it in the tree with an entrance animation and keep the toast outcome of AD-082
23. WHEN a user opens a post, comment or owner menu ("Mais opções") or a dialog (report, confirm) THEN the system SHALL animate it in and out, and a dialog SHALL keep trapping focus and closing on Esc as today

### S4: Search and notifications (P2)

**Acceptance Criteria**

24. WHEN a user opens `/search` THEN the system SHALL show the field and the results in the new look, the form still sending on Enter (AD-078)
25. WHEN a user opens `/notifications` THEN the system SHALL show the tabs "Todas" and "Não lidas (N)" with a shared sliding indicator, an unread row distinct from a read one by tint and a dot, and the empty states of AD-086 (6)
26. WHEN a user clicks "Marcar todas" THEN the system SHALL mark all as read as today, the unread tint fading out

### S5: New post, profiles, moderation, LGPD, 404/403 (P2)

**Acceptance Criteria**

27. WHEN a user opens `/new` THEN the system SHALL show the form in the new look with every field, the discard confirmation of AD-073 and the toast outcome of AD-082 unchanged
28. WHEN a user opens `/profile` or `/users/:id` THEN the system SHALL show the edit form or the public profile in the new look with its cards ("Seu perfil", "Atalhos"; the LGPD cards as built)
29. WHEN a moderator or admin opens `/moderation` THEN the system SHALL show the queue and its cases in the new look; a case being resolved SHALL leave the list with an exit animation
30. IF a route does not exist or the role is not allowed THEN the system SHALL show the 404 or 403 screen of today, in the new look
31. WHEN an account is deleted or the session ends THEN the system SHALL show the screens of web-lgpd in the new look, with the same sentences

### S6: Keycloak login theme (P2)

**Acceptance Criteria**

32. WHEN a user opens the Keycloak login page THEN the system SHALL show the form in the new look (same palette, font stack, radii and focus ring as the SPA, light and dark by the system setting), keeping "Lembrar-me" and "Esqueceu a senha?" (AD-068)
33. IF the login fails THEN the system SHALL show the error in the new look, under the field or above the form as today

### Cross-cutting (every slice)

34. The system SHALL keep every sentence, label, route, role rule and API call of today; a test that asserts one still passes without changing
35. The system SHALL stay readable at 320, 768, 1024, 1280 and 1920 px with no horizontal scroll and no overlap, and body text SHALL keep a contrast of at least 4.5:1 in both themes
36. The system SHALL use no `useEffect` (web CLAUDE.md); animation comes from `motion` components and CSS

## Out of scope

| Excluded | Why |
| --- | --- |
| Content in the right column other than the viewer's profile card | the request: "um espaço vago para algumas ideias no futuro"; no invented widgets, counts or trends, and the API has no totals |
| Any API, `openapi.json` or Flyway change | the request: "não deve tocar a API" |
| A new screen, route, role rule or sentence | this is a look, not a product change |
| Full-text search, new filters, a logo asset | not asked |
| Changes to the compose stack, CI or Dockerfiles | not needed; the theme is mounted already |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Palette and fonts | Primer neutral greys, blue accent, system font stack | user chose "Primer fiel (Recomendado)" | y |
| Animation library | `motion` ^15 | user chose "motion (Recomendado)" | y |
| Three-column width | 1280 px, icon-only navigation from 768 to 1279 px | user chose "3 colunas ≥1280px (Recomendado)" | y |
| Scope | every SPA screen and the Keycloak login theme | user chose "SPA + tema do Keycloak" | y |
| Dark theme | stays, by the toggle as today; the dark palette is Primer dark | the toggle exists and is not asked to go | n |
| Route changes | a short fade of the content on navigation, with `motion` and no effect | smooth without a flash; skipped under reduced motion | n |
| What the right column shows | photo, `@nickname`, `about`, link to `/profile`; nothing else | the request says "uma miniatura do perfil"; those fields are in `getMe` | n |
| Brand mark | the "CT" box becomes a plain "CT" mark in the top of the navigation | no logo asset exists | n |
| Sample data | none added | no capture binds | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

The prototype (AD-068) was the binding source of the old look. The user replaced it ("Eu não gostei do estilo brutalista"), so its colours, borders, shadows, fonts, the yellow highlight, the category-coloured post headers and the 1024 px rail no longer bind; its screens, sentences and flows still do.

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| Orange and beige, Space Grotesk and Space Mono | Primer greys, blue accent, system fonts | y - AD-102 |
| Hard black borders, offset shadows, yellow highlight | 1px hairlines, small radii, soft elevation only where a layer floats | y - AD-102 |
| Category-coloured post header band | A plain row with a category label | y - AD-102 |
| Left rail from 1024 px, one 72ch column | Icons-only rail from 768 px, three columns from 1280 px | y - AD-102 |

## Sources

- The user's request - `request.md` - binding - the look, the three columns, no API change, motion
- GitHub's web interface - non-binding - user: "um design parecido com o github" - informs density, hairlines, navigation and list rows
- AD-068, AD-069, AD-082, AD-083, AD-084, AD-102 in `.specs/STATE.md` - binding - what stays and what is superseded
