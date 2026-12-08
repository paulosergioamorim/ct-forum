# Web search

**Approved**: 2026-12-08 - user: "Aprovado, pode começar"
**Settled mid-build:** none
**Review:** sent at e5c59bf
**Fix pass:** done - the "Nada encontrado" state is now a left-aligned dashed block with a title and a grey sentence, as busca-nada-encontrado.png draws it (it was the generic centred empty box); tests added for criteria 8 (two blocks), 9 and 10. Not changed: criteria 19, 20, 21 and 23 have no automated test (checked by hand by the reviewer; 19 is the client's session rule, covered in `client.test.ts`), and the fix was not seen again in a browser.

## Problem

The web client has no way to find a post. `/search` is a placeholder that says "Em construção", and the "Buscar" button of the navigation leads to it. A student who remembers a thread ("as notas de Cálculo II") must scroll the feed until it appears, or give up. The API already searches titles and bodies (`searchPosts`, full-text `portuguese_unaccent`, AD-023, AD-076), skips deleted and removed posts, orders by relevance and pages by cursor, but nothing in the SPA calls it. The request gives no incident or measurement; the evidence is the placeholder in `packages/web/src/router.tsx`, `openapi.json` and the ROADMAP line "Telas para feed, post, comentários, votos, moderação".

When this ships, a student opens "Buscar", types a word, sends it, and sees the posts that match, most relevant first, optionally narrowed to one category; opening a result leads to the post; the search is a URL they can share or return to.

## Shape

This reuses the feed's category chips, the generated `searchPosts` hook family, `QueryState`, `useNearEnd`, `categoryTone`, `relativeTime` and the theme toggle, and adds one small feature, `features/search`, with its own result card. The rules that change an outcome (is the query valid, what the screen says for each state, the `Retry-After` sentence) are plain functions in `features/search`, tested without a browser; the component only calls them.

1. visitor submits the field or picks a chip -> `Search page` (new) - writes `q` and `cat` to the URL (nuqs); nothing is sent while the field is being typed
2. `Search page` (new) -> `searchRules` (new) - decides `initial`, `tooShort` or `ready` from `q`, checking it with `searchPostsQueryQSchema`
3. `ready` -> `useSearch` (new) -> `searchPosts` (exists) - one page at a time by `nextCursor`, with the id of the category whose slug is in `cat`
4. out: `SearchResultCard` (new) per item, `QueryState` (exists) for loading, error and empty, and `useNearEnd` (exists) asks for the next page
5. the visitor opens a card -> `/posts/:postId` (exists)

```mermaid
sequenceDiagram
    participant V as Visitor
    participant P as Search page
    participant R as searchRules
    participant H as useSearch
    participant A as searchPosts API
    participant Q as QueryState
    participant C as SearchResultCard
    participant N as useNearEnd
    V->>P: 1. submit "cálculo" / pick a chip
    P->>R: 2. state of q
    R-->>P: ready
    P->>H: 3. q, categoryId
    H->>A: GET /api/v1/posts/search
    A-->>H: items, nextCursor
    H-->>Q: 4. pages, loading, error
    Q->>C: 4. one card per item
    N->>H: 4. next page near the end
    V->>C: 5. opens a card (/posts/:postId)
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nothing changes meaning |
| stored data | nothing to migrate; no API, schema or contract change |
| readers | `router.tsx` serves `/search` from the new page instead of `Placeholder`; `.fallowrc.json` gains the rules of `features/search`; the navigation already links to `/search` |

```mermaid
erDiagram
    Category ||--o{ SearchResult : "groups"
    SearchResult }o--|| Author : "written by"
```

New: nothing - read only. One-way constraints: none.

```mermaid
stateDiagram-v2
    [*] --> Initial : q empty
    [*] --> TooShort : q has 1 character
    [*] --> Searching : q has 2 to 100 characters
    Initial --> Searching : submit a valid q
    TooShort --> Searching : submit a valid q
    Searching --> Results : 200 with items
    Searching --> NoResults : 200 without items
    Searching --> Failed : error or 429
    Failed --> Searching : "Tentar novamente"
    Results --> Searching : another q or chip
    Results --> Initial : submit an empty q
```

## Surface

None - nothing consumed outside. The screen is the route `/search` of the SPA, served to any logged-in user (the guard of the shell, as the feed).

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| none | - | - |

- Nothing else in this change is hard to reverse: no migration, no API change, no new dependency (nuqs and the generated client are already in).

## Criteria

### S1: Search a word and open a result (P1)

A student types a word, sends it and sees the matching posts, or the sentence that says why not.

**Acceptance Criteria**

1. WHEN a logged-in user opens `/search` with no `q` THEN the system SHALL show the empty state of `.specs/features/web-search/captures/busca-inicial-light.png` (`.specs/features/web-search/captures/busca.dc.html`), titled "O que você procura?" with the sentence "Busque em títulos e textos de posts publicados. Posts apagados ou removidos não aparecem.", and SHALL NOT call `searchPosts`
2. WHEN the user types in the field THEN the system SHALL NOT call the API; WHEN they press Enter THEN the system SHALL write the trimmed text to `?q=` and search
   - types "cál" then "cálculo" without Enter → no request; Enter → one request with `q=cálculo`
3. WHEN `/search?q=cálculo` loads THEN the system SHALL show the field filled with "cálculo" and the results of `.specs/features/web-search/captures/busca-resultados-light.png` (`.specs/features/web-search/captures/busca.dc.html`) without the highlight of the terms and without the line "N resultado(s)", with "mais relevantes primeiro" shown above the cards
4. WHERE a result is shown THEN the card SHALL show the category band (category name, `@nickname`, relative age), the title and `▲ score`, and SHALL NOT show a body excerpt, a comment count, a vote control or the viewer's vote
   - author `null` → "@usuário removido"; category unknown to `listCategories` → band without name
5. WHEN the user opens a card THEN the system SHALL go to `/posts/<id>`
6. IF `q` has 1 character after trimming THEN the system SHALL show the "Mais uma letra" state of `.specs/features/web-search/captures/busca-uma-letra.png` with the sentence "A busca precisa de 2 a 100 caracteres." and SHALL NOT call `searchPosts`
   - "a" → no request; "  a  " → no request; "ab" → request; 100 characters → request; 101 characters (pasted into the URL) → no request, same sentence
7. WHEN the user submits an empty field or only spaces THEN the system SHALL remove `q` from the URL and show the state of criterion 1
8. WHEN the search answers 200 with no items THEN the system SHALL show the state of `.specs/features/web-search/captures/busca-nada-encontrado.png` titled "Nada encontrado" with "Nenhum post para “<q>”." (and, with a category chosen, "Nenhum post para “<q>” em <categoria>. Tente outra categoria.")
9. WHILE the first page loads THEN the system SHALL show "Carregando…" only after 200 ms, as the feed (commit 2875d13)
10. WHEN the user uses "Alternar tema claro e escuro" in the top bar THEN the system SHALL switch the theme as in the feed, keeping the choice for the next visit

### S2: Narrow by category (P1)

The same search, limited to one category.

**Acceptance Criteria**

11. WHEN the screen shows THEN the system SHALL show the chips "Todas" and one per category of `listCategories`, as `.specs/features/web-search/captures/busca-resultados-light.png` draws them, with "Todas" pressed when `cat` is absent
12. WHEN the user picks a chip THEN the system SHALL write its slug to `?cat=` (or remove it for "Todas"), mark it pressed, and, WHERE `q` is valid, search again with that category's id
   - `/search?q=cálculo&cat=calculo` → one request with `categoryId=<id of calculo>`
13. IF `cat` is a slug no category has THEN the system SHALL treat it as "Todas" and SHALL NOT show an error
14. WHEN the user picks a chip and `q` is empty or has 1 character THEN the system SHALL keep the state of criterion 1 or 6 and the chip pressed

### S3: Scroll, failure and rate limit (P2)

The list grows by scroll and fails in a way the user can act on.

**Acceptance Criteria**

15. WHEN the user scrolls near the end of a list whose last page had `nextCursor` THEN the system SHALL ask the next page with that cursor and append it, without the button "Carregar mais" and without repeating a card
16. IF the first page fails THEN the system SHALL show the `detail` of the answer with "Tentar novamente", which asks the same page again
17. IF the first page answers 429 `rate_limited` with `Retry-After: 12` THEN the system SHALL show "Muitas buscas. Tente de novo em 12 segundos." with "Tentar novamente"
   - `Retry-After: 1` → "…em 1 segundo."; header absent → "Muitas buscas. Tente de novo em instantes."
18. IF a later page fails (429 included) THEN the system SHALL keep the cards already shown and add below them the alert "Não foi possível carregar mais posts." (for 429, the sentence of criterion 17) with "Tentar novamente" for that page
19. IF the answer is 401 THEN the system SHALL follow the session rule of the client (the login restarts), not show an error card

### Screens and widths

20. WHEN the viewport is under 1024 px THEN the system SHALL draw the top bar of the captures (back arrow to `/`, the field, the theme toggle) and no bottom navigation, as `Post` and `Novo`
21. WHEN the viewport is 1024 px or wider THEN the system SHALL keep the shell's rail and header and draw the field and the chips at the top of the content column, at most 72ch wide
22. WHEN the user uses the back arrow THEN the system SHALL go to `/`
23. WHEN the theme is dark THEN the system SHALL match `.specs/features/web-search/captures/busca-inicial-dark.png` and `.specs/features/web-search/captures/busca-resultados-dark.png` with the theme tokens, never a colour literal

## Out of scope

| Excluded | Why |
| --- | --- |
| Highlight of the matched terms | user: "Sem destaque" (AD-077) |
| Body excerpt and comment count in the card | `SearchResult` has no `preview` or `commentCount`; extending the API is not asked (AD-077) |
| Total of results | `SearchPage` has no total (AD-077) |
| Vote on a result | `SearchResult` has no `myVote` (ai-memory `decisions/web-search-results-no-myvote`); the vote stays on the post screen |
| Search box in the feed header, suggestions, search history | not drawn in the prototype or declined (AD-077) |
| Search inside comments, other sorts, a period filter | the API searches posts only, by relevance |
| `/moderation`, `/notifications`, `/admin` screens | later plans; their placeholders stay |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| How the field sends | Enter only; no submit button | the prototype draws no button; a phone keyboard has "buscar"; the user said "ao enviar (Enter ou botão)" | n |
| Category in the URL | the slug in `cat`, as the feed, not `categoryId` | one convention for both screens; a slug is readable | n |
| Page size | 20 (the API default) | same as the feed | n |
| Unsent draft when the URL changes | the field shows `q` from the URL (reset by `key`) | back and forward must show what was searched | n |
| Title for a `q` over 100 characters | "Busca longa demais" (the sentence is the one of criterion 6) | the plan fixes the sentence, not this title | n |
| `<title>` | "Buscar · Fórum" | the feed uses "Início · Fórum" | n |
| Sample data of the prototype in the running app | none | user: "Não levar" (AD-077) | y |
| Departures from the prototype | as `AD-077` | user answered Q14 to Q19 "sim a todas" | y |

**Open questions:** none - all resolved or logged above.

## Differences from the source

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| terms highlighted in yellow in title and body | no highlight | y - AD-077 |
| excerpt of the body and "N comentários" in the card | neither | y - AD-077 |
| "N resultado(s)" | not shown | y - AD-077 |
| suggestion buttons "integrais", "estágio", "laboratório" | not shown | y - AD-077 |
| button "Carregar mais" | infinite scroll | y - AD-077 |
| "(validation_failed)" in the sentence for one character | the sentence without the code | y - AD-077 |
| sample posts | the real posts of the API | y - AD-077 |
| only a 390x844 layout | desktop layout from 1024 px, as the other screens | y - AD-068 |

## Sources

- Design prototype "Fórum universitário — protótipo de design", https://claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA, version `1796729642-8bb3`, read 2026-12-08 - binding - artboard `Busca`
- ![busca-inicial-light](captures/busca-inicial-light.png) - binding - the empty state
- ![busca-inicial-dark](captures/busca-inicial-dark.png) - binding - the empty state, dark
- ![busca-resultados-light](captures/busca-resultados-light.png) - binding - results with chips (the highlight, the excerpt, the comment count and "N resultado(s)" it draws are departures)
- ![busca-resultados-dark](captures/busca-resultados-dark.png) - binding - results, dark
- ![busca-nada-encontrado](captures/busca-nada-encontrado.png) - binding - no results
- ![busca-uma-letra](captures/busca-uma-letra.png) - binding - one character
- `captures/busca.dc.html` - binding - the artboard source, copied as read; `captures/render.mjs` makes the PNGs (390x844, scale 2)
- `packages/api/openapi.json` `searchPosts` - binding - `q` 2 to 100, `categoryId`, `cursor`, `limit` 1 to 50 (default 20), 429 with `Retry-After`
- user, 2026-12-08: answers to Q1 to Q19 of the grilling, in `request.md`
