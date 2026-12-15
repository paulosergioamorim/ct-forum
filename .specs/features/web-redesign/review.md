# Review: web-redesign

Fresh reviewer, 2026-12-15, commits 7ceabd4..3f9761f (after 00322c8); the tree was clean.

**Verdict: the request is met; fix before delivery.** The GitHub look, the three columns, the profile card, `motion` next to Sonner and the untouched API are all there. Criteria 20 and 29 fail in a state a user can reach, 13, 23 and 35 fail in part, and `pnpm check` is not reliably green.

## Problems, by severity

### 1. High: a failed next page wipes the Feed (criterion 20); the comments do the same
- Seen (next page stubbed as 500): the 20 posts disappear and the only text is "Internal Server Error / Tentar novamente". "Não foi possível carregar mais posts." never shows. On `/posts/:id`, 10 comments became 0 with the same box.
- Cause: `pages/Feed.tsx` and `pages/PostPage.tsx` give the whole infinite query to `QueryState`, which draws the error whenever `query.error` is set, also for a later page. Search, Notificações and Moderação avoid it with `firstPage` (`error: isFetchNextPageError ? null : error`).
- The fault is older than this branch (same `QueryState query={feed}` at 00322c8), but criterion 20 states the sentence and it does not happen.
- No test covers it: `Feed.test.tsx` and `PostPage.test.tsx` only ever set `isFetchNextPageError: false`.

### 2. Medium: the last open case leaves the queue with no exit animation (criterion 29)
- Seen (queue stubbed with 3 cases, each dismissed): the first two fade out and the rest glide up; the third is replaced by "Fila vazia" in one frame, at opacity 1.00. A queue of one case always behaves so.
- Cause: `pages/ModerationPage.tsx` returns `<EmptyQueue>` when `reports.length === 0`, which unmounts the `AnimatePresence` before it can run the exit.
- No test covers the exit.

### 3. Medium: `pnpm check` fails at times on a test this branch changed
- My first `pnpm check` exited 1: `OwnerMenu.test.tsx:226`, criterion 25, focus on `<body>` instead of the menu button. Then 2 of 2 full test runs and 4 of 4 runs of the file passed; with the CPU loaded, 1 of 8 runs failed the same way.
- Cause: the test waits for the dialog to leave the DOM, then reads the focus at once, but the focus returns in `onExitComplete`. The focus check must be inside the `waitFor`. `ReportSheet.test.tsx` (Cancelar/Fechar, Escape) has the same pattern.
- `vite build`, run alone, passes.

### 4. Medium: Escape on "Descartar este post?" loses the keyboard focus (criteria 23, 27)
- Seen on `/new`: open the dialog from the X by keyboard, press Escape: focus is on `BODY`. "Voltar" does the same. The report and delete dialogs do give it back.
- Cause: `Modal` now prevents the native close, so the browser no longer restores the focus, and the `AnimatePresence` in `NewPostPage.tsx` is the only dialog one without `onExitComplete`. By reading the old code, Escape closed natively there and restored the focus; I did not run the old version.
- The Escape test in `NewPostPage.test.tsx` checks the kept text, not the focus, so it passes.

### 5. Low: some movement is left under reduced motion (criterion 13)
- Closing a dialog: on the first exit frame it jumps 12 px down and to 97% size while still about 94% opaque, then fades. A menu jumps to 95% size the same way. `reducedMotion="user"` makes the transform instant, it does not drop it. Entrances are clean.
- The upload bar in `NewPostPage.tsx` gained `transition-transform duration-200`, which is CSS, so `MotionConfig` does not reach it: computed 0.2 s with `reduce` on.
- No test covers criterion 13.

### 6. Low: primary button text is 4.16:1 on hover in the dark theme (criterion 35)
- White on `--primary-hover` `#2a78f0` (measured on "Criar post"); 4.5:1 is asked. At rest it is 4.63:1. `forum.css` has the same pair for the login button.

### 7. Low: your own nickname is cut at 320 px on `/users/:id` (criterion 35)
- "@student" reads "@stud…" beside "Editar". The old layout had the same truncated row.

## Observation, not a defect against the plan
- A sent comment animates in at the end of the tree. From the top of a long post that is off screen (about 2100 px down), so only the toast is seen. The page did not scroll to it before either.

## The request, sentence by sentence

| Request | Result |
| --- | --- |
| Not brutalist, like GitHub | Met: hairlines, small radii, neutral greys, blue accent, system font, list rows, light and dark, login page too |
| Desktop, three columns: navigation, posts (the widest), free space with a small profile | Met: at 1280 px they are 256, 632 and 296 px wide; the third holds only the profile card |
| Do not touch the API, ask if something is missing | Met: no file under `packages/api` changed; the card reads `getMe` |
| Smoother animations, using Sonner, and explore other libraries | Met, except problems 2 and 5: `motion` added, the plan records the alternatives, Sonner restyled |

## Criteria

| Criteria | Result | How checked |
| --- | --- | --- |
| 1 | pass | tokens read; token and literal tests |
| 2-4 | pass | browser at 767, 768, 1279 and 1280 px |
| 5 | pass | "Notificações" clicked: marker sampled frame by frame, `aria-current` moved |
| 6, 8 | pass | by code and link tests; not clicked |
| 7, 9 | pass | real data; stubbed long name and text, `getMe` pending and 500 (column empty) |
| 10 | pass | toggled, kept after reload |
| 11 | pass | count and name seen; link by test |
| 12 | pass | 12 Tab stops had the 2 px accent ring; selection and scrollbar by code |
| 13 | **partial** | problem 5 |
| 14 | pass | toasts at 1280, 768, 390 and 320 px; above the tab bar |
| 15, 16, 18, 19 | pass | real data; stubbed vote and empty list |
| 17 | pass | 20 stubbed posts: 8 steps, largest delay 210 ms by the rule |
| 20 | **fail** | problem 1 |
| 21, 22 | pass | post with table, code and long word; stubbed comment |
| 23 | **partial** | menu and dialogs animate, focus stays out of the page behind, Escape closes; problem 4 |
| 24-26 | pass | search by URL, Enter by test; stubbed unread rows, tint fades in about 300 ms |
| 27 | **partial** | fields and dialog seen; problem 4; publishing by test only |
| 28, 30 | pass | `/profile`, `/users/:id`, scheduled deletion (stub), 404, 403 |
| 29 | **partial** | problem 2 |
| 31 | pass | deleted account stubbed; the failed sign-in screen by code only |
| 32, 33 | pass | login at 320 and 1280 px in both themes; failed login with an unknown user |
| 34 | pass | sentences and labels compared in the diff; changed tests cover look or exit timing |
| 35 | **partial** | problems 6 and 7; otherwise no horizontal overflow at the five widths and no axe contrast violation at 320 and 1280 px |
| 36 | pass | no `useEffect` added |

## Would the tests fail if the rule were wrong?

| Rule | Answer |
| --- | --- |
| Entrance delay (17) | Yes for the function. No test checks that the lists pass `index` |
| Profile card content and link (7, 8), empty column (9) | Yes |
| Column widths (2-4) | Only if the class names change; jsdom applies no CSS. The 768 px rail has no test of its own |
| Palette and fonts (1) | Yes for the 8 colours listed per theme; `--primary-hover` is not among them |
| No colour literal (1) | Yes for hex; `rgb()` would pass |
| `aria-current` (5), bell name (11), toasts (14) | Yes; the marker and toast position are not tested |
| Focus returns from a dialog (23) | Yes for owner menu and report, but flaky (problem 3); not tested for the discard dialog |
| Failed next page of the Feed (20), exit of a case (29), reduced motion (13) | No test |

## How it was checked
- Own Chromium through `@playwright/test`: 15 screen and user pairs at 320, 768, 1024, 1280 and 1920 px in both themes, as `student` and `admin`; `moderator` for the queue.
- Every write to the API was stubbed or blocked in the browser. The one real request beyond sign-ins was three failed logins with a user that does not exist.
- Stubbed: votes, sent comment, unread notifications, moderation queue, empty and 20-post feed, failed pages, `getMe` states, upload, scheduled deletion, deleted account.
- `e2e/notifications.spec.ts`: 6 of 6 pass. `e2e/toasts.spec.ts` was not run, as a vote in it may reach the real API.
- Screenshots: `/home/paulosergio/.claude/jobs/b286be57/tmp/review`. The temporary scripts were deleted.

## Validation with the Playwright MCP

A second fresh sub-agent used the app as a user, criterion by criterion: 33 of 36 passed. It found the same failures of criteria 20, 27 and 35 as above, and:

- pages already visited opened mid-scroll (older than the branch): fixed in the fix pass;
- left as they were, all older than the branch: an options menu closes only with Escape or its own button and can be clipped near the bottom of a phone; Back does not bring the feed to where it was; the navigation comes after the content in Tab order; "Editar" on a comment and a second vote with Enter drop the focus; there is no `favicon.ico`.
