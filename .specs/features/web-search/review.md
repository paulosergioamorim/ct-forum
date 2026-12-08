# Review: web-search

Range: commits after c565582 (ba7fb4f, 5573736, e5c59bf) plus the uncommitted edit of `plan.md` (only the "Review:" header line). The modified files under `packages/api` were ignored.

## Verdict

Almost everything the request and the plan ask for is built and works in the running app. One real departure from a binding capture: **the "Nada encontrado" state does not look like `busca-nada-encontrado.png`** (problem 1). Nothing else blocks. The tests for the rules are good; the tests for the screen cannot catch problem 1 (problem 2).

## How it was checked

- Playwright MCP tools were available and used, at 390x844 and 1280x800, logged in as `student`.
- The running database has no categories and no posts, so no post could be created through the screens (the new-post screen needs a category). I therefore **stubbed the responses in the browser** with `page.route` for `GET /api/v1/categories` and `GET /api/v1/posts/search` (3 categories, 22 results in 2 pages with cursor `c2`, an empty answer for `q=vazio`, and 429/500 answers on demand). The database and the API were not touched. The stub's 500 lacks the `code` field, so the app showed "Internal Server Error" instead of my `detail`; that is my stub, not a defect.
- I toggled the theme during the check and put it back to light.
- Reading the access token from storage to call the API directly was refused by the permission system, so the API itself was not called by hand.
- Ran `pnpm vitest run` on the search page, the search feature and the router tests: 54 passed.

## Request sentence by sentence

| Request | Result |
| --- | --- |
| first screen `/search` | Done (route replaces the placeholder; `<title>` "Buscar · Fórum") |
| follows the prototype, departures recorded | Done, but see problem 1 (an unrecorded departure) |
| `q` and `categoryId` live in the URL (nuqs) | Done; the URL carries `q` and the slug `cat` (plan assumption, not `categoryId`); the request is met by the slug, the API gets `categoryId` |
| runs on submit, no useEffect, no debounce | Verified: typing "cál" then "integrais" sent no request; Enter sent one (`?q=integrais&limit=20`) |
| reuse feed card and infinite scroll, no myVote, score only | Reused chips, `categoryTone`, `useNearEnd`, `QueryState`; the card has its own component (as the plan says); no vote control. Scrolling to the end appended page 2 (22 cards, no duplicate, no "Carregar mais") |
| category filter with the feed's chips | Done: chip writes `cat`, request carries the category id, "Todas" removes it |
| states: initial, loading, no results, error, 429 with Retry-After keeping loaded results | Done. Initial, no results, 429 first page ("em 12 segundos", "em 1 segundo", "em instantes" for absent or non-numeric header), 500 first page with retry that recovers, later-page 429 and 500 keep the 20 cards, add the alert and retry gives 22 cards. Loading: uses the shared `Loading` (CSS delay of 200 ms); the text is in the DOM from the first frame and hidden by CSS, I did not measure the CSS delay visually |
| `q` validated by the Kubb zod schema, 2 to 100, empty does not search | Done: `a` and `  a  ` no request, `ab` and 100 chars one request, 101 chars (URL) no request, empty submit removes `q` |
| no highlight | Done |
| only the route `/search`, no field in the feed header | Done |
| EARS criteria, pure-rule and component tests, final validation by subagent | Tests exist; this review is the validation |
| "Sem destaque", AD-077 departures (no excerpt, no count, no "N resultado(s)", no suggestion buttons) | Done, confirmed on screen |

## Criteria checked in the app

1 ok. 2 ok. 3 ok ("mais relevantes primeiro", no count). 4 ok (band with category name, `@usuário removido` for a null author, band without name for an unknown category id, title, score). 5 ok (card goes to `/posts/aaaaaaaa-...03`). 6 ok. 7 ok. 8 text ok, **look wrong** (problem 1). 9 not measured. 10 ok in the shell (toggle switches to dark and back; the card pages keep it). 11 ok. 12 ok. 13 ok (`cat=nope` acts as "Todas", request has no `categoryId`, no error). 14 ok (`q=a&cat=calculo` keeps the sentence and the chip pressed; picking another chip keeps the sentence). 15 ok. 16 ok. 17 ok. 18 ok. 19 not exercised (the 401 rule lives in `api/client.ts` and was not changed; no test of search for it). 20 ok at 390: top bar with back arrow, field and theme toggle, no bottom navigation. 21 ok at 1280: rail and header kept, field and chips at the top of the column, no back arrow or second toggle. 22 ok (arrow goes to `/`). 23 dark initial and dark results look like the dark captures apart from the intended departures; tokens are used.

Captures compared (390 wide, product vs capture): inicial light and dark (same layout; the three suggestion buttons are absent, as decided), resultados light and dark (same top bar, chips, card band and score; highlight, excerpt, comment count and "2 resultado(s)" absent, as decided), uma-letra (same, without "(validation_failed)", as decided), nada-encontrado (**differs**).

## Problems

### 1. "Nada encontrado" does not match its binding capture (medium)

`busca-nada-encontrado.png` shows a left-aligned dashed card whose title "Nada encontrado" is in the display face at about 20 px, and a second line "Nenhum post para “xyzzy”." in grey mono, like the initial and "Mais uma letra" cards. The running app (390 and 1280, `q=vazio`) shows both lines in one centred bold mono block, with no title/sentence hierarchy. Cause: `SearchPage.tsx` passes the two lines to `QueryState` as `emptyMessage` (`Nada encontrado<br/>Nenhum post…`), and `QueryState` renders its generic empty box. The other two empty-ish states of the same screen (initial, one letter) were built with `hintClass` and match their captures, so this one is inconsistent inside the screen. The plan's "Differences from the source" table does not list this as a departure, so it is not approved. Text and wording are right; only the look is not.

### 2. Tests cannot fail on problem 1, and several criteria have no test (low)

- Criterion 8 test (`SearchPage.test.tsx`, "no items shows Nada encontrado") only looks for the text with a regex; it would still pass with the wrong layout, and would also pass if the title and the sentence were merged. It would fail if the wording or the category variant were wrong, which is what it claims.
- No test for criteria 9 (200 ms), 10, 19, 20, 21, 23. 20, 21 and 23 are visual and were checked here; 9 depends on the shared `Loading` component (tested elsewhere, not for search); 19 is not exercised for search at all.
- Criterion 15 "without repeating a card" is not asserted by a test (I saw no duplicates with the stub). The hook test `search.test.tsx` asserts the cursor of the second request, the page test mocks the hook, so the pair does cover the rule.

### 3. Minor, no action needed unless the owner wants it

- 101 characters in the URL show the title "Busca longa demais" (the plan only fixes the sentence "A busca precisa de 2 a 100 caracteres."; the title for this case is not in the spec). Harmless.
- The field has `maxLength=100`, but a URL with 101 characters fills the field with all 101 (defaultValue is not limited); consistent with the "same sentence" rule.
- Test coverage that holds up (would fail if the rule were wrong): `searchRules.test.ts` (boundaries 1, 2, 100, 101, trimming, empty submit, 429 singular/plural/absent header, non-429 gives no sentence), criteria 2, 6, 7, 12, 13, 14, 15, 16, 17, 18 in `SearchPage.test.tsx`. Criterion 3's assertion `toEqual({ q: 'cálculo' })` would not notice a stray `categoryId: undefined`, which is the intended behaviour.

## Housekeeping

- `plan.md` header still says "Fix pass: pending", which is correct until the fix pass; its uncommitted edit is only "Review: sent at e5c59bf".
- `.fallowrc.json` got `features/search` in every boundary list; consistent with the other features.
