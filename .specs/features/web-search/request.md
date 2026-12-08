# Request (verbatim)

Qual o próximo passo do ROADMAP frontend

(Claude answered: the search screen `/search`, still a placeholder, and offered to open the plan. The user answered "sim" to the grilling started with `/mattpocock-skills:grilling sim`, then:)

Sim
sim
sim
sim
sim, e salvar essa decisão de que SearchResult não traz myVote e reaproveita os componentes no ai-memory
sim
sim
sim

Sim. Q9, é possível usar fazer o hilight só no front?

Sem destaque

sim, pode seguir

Binding source: the artboard `Busca` of the design prototype (https://claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA, version `1796729642-8bb3`, AD-068), to be exported to `captures/`.

## Answers given in the grilling (round 1 and 2)

- First screen: `/search` (not `/moderation`).
- Follows the prototype; departures are recorded as decisions.
- `q` and `categoryId` live in the URL (nuqs).
- The search runs on submit (Enter or button), no `useEffect`, no debounce.
- Reuse the feed's post card and infinite scroll; `SearchResult` has no `myVote`, so the card shows the score only (saved in ai-memory: `decisions/web-search-results-no-myvote.md`).
- Category filter with the feed's chips.
- States: initial, loading, no results, error and 429 (with `Retry-After`, keeping the loaded results).
- `q` validated by the Kubb zod schema (2 to 100 characters); empty `q` does not search.
- No highlight of the matched terms.
- Only the route `/search`, no search field in the feed header.
- EARS criteria; pure-rule and component tests; final validation by a subagent with Playwright MCP, report in `review.md`.
