# Review: web-feed-post

Reviewed range: commits after 138b5f3 up to 2875d13, plus the uncommitted plan.md edit ("Review: sent at 2875d13").
Reviewer: fresh agent, no code changed, nothing committed.

## Verdict

Mostly delivered, with gaps. The API half (criteria 1-3, 32) is complete and its tests are sound. The web half implements every criterion 4-29 that I could reach, and the screens match the captures except for two layout departures (below). I do not approve it as "done" yet because of one likely data bug (F1), two unrecorded departures from the binding captures (F2, F3), and a missing step the repo requires (F4).

Checks run
- `pnpm check` (generate, biome, tsc, 229 vitest tests, build): pass.
- `./gradlew test --tests '*PostService*' --tests '*PostControllerTest' --tests '*OpenApiContractTest' ktlintCheck`: pass.
- No `useEffect` in the new code (the only one is the pre-existing, approved `RequireLogin`); no colour literals in `.tsx`.

Browser (Playwright MCP, logged in as `student`, real data, read-only)
- 390x844 light: Feed and Post compared with `main-light.png` / `post-light.png`; the report sheet with `post-denuncia.png`; Post in dark against `post-dark.png`. Escape closes the sheet and returns focus to the opening flag.
- 1280x800: `?cat=calculo&sort=top` selects "Cálculo" and "Top" (`aria-pressed`), one card, card width 695 px (within 72ch), no control under 44 px.
- Stub (browser route, response rewritten in flight, no data changed): the comment list with a root `REMOVED_BY_MODERATOR` with null author and a reply `DELETED_BY_AUTHOR`. Result: "@usuário removido ... [removido pela moderação]" and "[apagado pelo autor]", replies still shown, no vote/reply/report controls on either (criteria 12, 13). Depth indent measured 0/16/32/32 px for depths 1-4 (criterion 11).
- Not exercised in the browser: sending a report, posting a comment, voting, editing and deleting (the permission layer refused the clicks that write, and I must not change the data). The page 2 / duplicate scenario (F1) was also refused. Those criteria are judged from code and tests only.
- Dark `main-dark.png` and `post-denuncia-enviada.png` were not rendered at the app; the dark Post matched except for F2/F3.

## Problems

### F1 (medium, unverified in browser): a new root comment can appear twice
`packages/web/src/lib/commentCache.ts` `addComment` puts a new root at the end of the last loaded page and keeps `nextCursor` (criterion 18 literally asks for this). But the API orders roots oldest first, so the new comment is also the last item of the final page on the server. When the user then scrolls and the next page loads, that comment comes back from the server and is rendered a second time (same `key`, React duplicate-key warning). It happens on any post with more roots than one page (more than 20) when the user comments before reaching the end. The test `commentCache.test.ts` ("with later pages not loaded ...") asserts only the insertion, never what happens when the next page arrives, so it would not catch this. Fix idea: drop ids already present when merging pages, or refetch instead of appending when `nextCursor` is not null.

### F2 (medium): the comment composer is not pinned
In `post-light.png` and `post-dark.png` the composer ("Escreva um comentário…" and the send button) is fixed at the bottom of the screen and replaces the tab bar. In the app it sits after the last comment, in the page flow, with the tab bar below (measured: textarea at y 689-737 only after scrolling to the end). Criterion 9 binds the captures, criterion 18 does not say where the composer goes, and AD-071 / "Differences from the source" do not list this departure.

### F3 (low-medium): two header bars on the Post
The capture has one header: back arrow, "Post", theme toggle, "..." menu. The app keeps the shell header ("CT Fórum", theme, bell) and adds a second row with the arrow, "Post" and "...". Same: not in "Differences from the source".

### F4 (process): no validation report in review.md
`packages/web/CLAUDE.md` requires a fresh subagent to validate screens with the Playwright MCP before the feature is called delivered, with its per-criterion report in `review.md`. No `review.md` existed before this one and the plan has no mention of such a run. This review covers part of it (see "not exercised"), but the full per-criterion pass at both sizes, including votes, comments, edit, delete and report sending, has not been recorded.

### F5 (low): unrecorded departure from criterion 7
Commit 2875d13 makes "Carregando…" invisible for the first 200 ms (`Loading`, CSS `loading-delay`). Criterion 7 says the first page SHALL show "Carregando…" while it loads. The text is in the DOM from the first frame, so tests and screen readers see it, but a user sees nothing for 200 ms. Reasonable, but it is a change of the criterion with no AD or plan edit.

### F6 (low): wrong singular in the card's comment link
`PostCard.tsx` uses ``aria-label={`${post.commentCount} comentários`}``; the accessibility tree shows "1 comentários". `commentsLabel` (used in the Post heading) already handles the singular, and the plan's assumption table asks for "1 comentário".

### F7 (low): the visual weight of the vote box
The vote box border in the captures is thicker and grey; in the app it is a thin border. Cosmetic.

## Rule-by-rule: would the test fail if the rule were wrong?

| Criterion | Test | Fails if wrong? |
| --- | --- | --- |
| 1 (all categories, order, absent deleted/removed, limit 51) | `PostServiceFeedAllTest` | `new` order and absence: yes. `top` and `hot` are only asserted non-empty, so a wrong order for them without a category would pass |
| 2 (categoryId equals category route, 404, 400) | `PostServiceFeedAllTest`, `PostControllerTest` | Yes for filter and codes; the "exactly what the category route answers" is checked on one post, not by comparing the two routes |
| 3 (counts in any state, 200 chars, no markup, statement count) | `PostServiceFeedAllTest` | Yes: 3 comments with 1 removed, 2 files, preview 200 without `*` and without the title, empty body; statement count equal for 1 and 20 posts |
| 4 (card content, chips, tabs) | `Feed.test.tsx`, `relativeTime.test.ts` | Yes: every age boundary of the plan is a row |
| 5 (`?cat`, `?sort`, unknown cat, no period) | `Feed.test.tsx`, `feedParams.test.ts` | Yes |
| 6 (one request, no Carregando without cursor) | `Feed.test.tsx` | Mostly: the IntersectionObserver is mocked, so "two fast scrolls" is tested as a guard, not as a real scroll; real behaviour was not seen in the browser |
| 7 | `Feed.test.tsx` | Yes (the 200 ms delay is not tested at the CSS level, F5) |
| 8 | `Feed.test.tsx` | Yes |
| 9, 10, 12-15 | `PostPage.test.tsx`, `commentTree.test.ts` | Yes; the placeholder of a deleted post is in a table at line 153, the indent test checks the class for depths 1-4 |
| 11 (next roots once, no 2nd request) | `PostPage.test.tsx` | Yes, same mock caveat as 6 |
| 16, 17 | `voteAction.test.ts`, `VoteBox.test.tsx` | Yes: PUT/DELETE choice, score deltas, disabled while in flight, 409 reload |
| 18-21 | `CommentComposer.test.tsx`, `commentForm.test.ts`, `commentCache.test.ts`, `PostPage.test.tsx` | Yes for each sentence and the limits; the insertion with an unloaded next page passes but misses F1 |
| 22-25 | `OwnerMenu.test.tsx`, `editRules.test.ts`, `editCache.test.ts` | Yes (title of 2 characters, unchanged text, 422 window, delete dialog Cancel/Escape) |
| 26-29 | `ReportSheet.test.tsx`, `reportForm.test.ts` | Yes; focus return seen in the browser too |
| 30 | no test for 390/1280 or 44 px except `VoteBox` | Partly: seen by measurement here, not guarded |
| 31 | none | Checked by grep here |
| 32 | `OpenApiContractTest`, `pnpm check` | Yes |

## What was implemented and checks out
- `GET /api/v1/posts` with optional `categoryId`, sort/period/cursor as the category route; `PostSummary.commentCount/attachmentCount/preview` and `PostResponse.commentCount` all required; counts by one grouped statement per page; every `PostResponse` path (get, create, update) goes through the same `toResponse`, so the count is never a stale 0.
- Feed: chips (`Todas` + categories), tabs, URL parameters, infinite scroll by a ref-callback observer (no effect), empty/loading/error states, card with author, age, category, preview, votes, comment count, attachment mark.
- Post: header, edited mark, `Markdown`, attachments as links, comment tree, "autor"/"você", placeholders, composer, reply target, owner menu, edit, delete dialog, report sheet.
- AD-071 and AD-072 are in `STATE.md` and match the code.
