# Review: phase-1-mvp

Base 5d135f6, head 2aab2fa (clean tree, nothing uncommitted). Reviewer did not change code, data or commit.

## Verdict

**Approve with minor findings.** Everything the request and the plan ask for is built, and the criteria 1-49 are each covered by a test that would fail if the rule were wrong. No blocking problem.

Evidence run: `./gradlew cleanTest test` rebuilt from scratch with Docker/Testcontainers: 184 tests, 0 failures, 0 skipped. `./gradlew build` was green (ktlint, OpenAPI contract, `ModularityTest`). No screens exist (no captures), so there was nothing to compare visually. I did not start the compose stack: every behaviour is exercised against real Postgres by the integration tests, and `KeycloakLoginTest` covers real tokens. No data was touched and no stack was created, so there was nothing to clean up.

## Request, sentence by sentence

Request: "Escreve o plano da Fase 1 com as ondas" plus the earlier "analise na etapa 1 o que pode ser desenvolvido em paralelo com subagents + worktrees ... teto de 2-3 subagents".

- Plan of Phase 1: `plan.md` covers ROADMAP F1-S1..S7 with EARS criteria 1-49, doors, surface, out of scope. Done.
- "com as ondas": a "Build waves" section exists (step 0 serial, wave A, integration, wave B, integration). The git history follows it: step 0 (774ca8e, 95dd30b), wave A (1854d33, 9bc0869, 237bd7f, f7c87d7, merge 89a4043), wave B (31429f0, d1bdb0e, 0cd763a, merge 73abde5), then serial S4 top, comment votes, S8. Migrations V2..V8 match the reserved numbers.
- "teto de 2-3 subagents": plan uses at most 2 at once, inside the ceiling. It dropped the third agent (ltree spike) and moved S4 into wave B agent 2, with a stated reason (root_id + depth removes the need for ltree). This differs from the wave proposal recorded in `request.md`, but is explained in the plan and was approved by the user.
- "Para mim parece um desenvolvimento bem linear": the plan answers it honestly (a free agent slot is left unused because the remaining slices depend on each other).

## Criteria and their tests

Each rule below was read against its test. "Fails if wrong" means a plausible wrong implementation turns the test red.

| Criteria | Test | Fails if the rule is wrong? |
| --- | --- | --- |
| 1-3 nickname (regex bounds 2/3/30/31, case-insensitive uniqueness, own case change) | `MeNicknameTest` | Yes, every boundary is asserted |
| 4-9 categories (trim, slug pattern, 409 by name then slug, slug immutable on PATCH, order by lower(name), admin ping gone) | `CategoryTest` | Yes. Note: a slug differing only by case cannot reach 409, it fails the slug pattern first (400), which is consistent with criterion 4 |
| 10-17 posts | `PostTest`, `ContentPolicyTest` | Yes; the policy test pins "author checked before state" |
| 18-23 feed `new` and `top` | `FeedNewTest`, `FeedTopTest` | Yes: 45 posts in 20/20/5 with an insert between pages, deletion between pages, 6d23h / 7d1min period boundaries, tie by newest, and the statement count (4 for 1 post and 4 for 20 posts by 20 authors) catches an N+1 |
| 24-30 comments | `CommentTest`, `ContentPolicyCommentTest` | Yes: depth 5 gives 6, depth 6 gives 422, a parent of another post gives 404, placeholder keeps replies and score |
| 31-37 post votes | `PostVoteTest` | Yes: concurrency tests add a `pg_sleep` trigger on `post_vote` and `post`, so a read-then-write score would lose updates (the plan asked for a barrier test that fails in that case; AD-019 explains why a barrier alone is not deterministic) |
| 38 comment votes | `CommentVoteTest` | Yes, same coverage as posts |
| 39-44 ban | `BanTest`, `WriteGateTest`, `WriteGateCoverageTest` | Yes: the coverage test discovers every non-GET `/api/v1` mapping (a probe controller proves a future route is caught), calls it as a banned ADMIN+MODERATOR and requires 403 `user_banned`; a guard test makes sure the enumeration is not empty |
| 45-48 removal | `RemovalTest` | Yes: two moderators removing at once give 204 and 409 with one action; criterion 48 searches the secret reason in post, feed, comments and `/me` for four readers |
| 49 OpenAPI and modules | `OpenApiContractTest`, `ModularityTest` | Yes. `content` and `moderation` do not import `profile.internal` (grep found none) |

## Problems found

None blocks approval. Ordered by weight.

1. **Criterion 43 is only literally true for ADMIN+MODERATOR.** The criterion says `user_banned` comes "antes de qualquer outra checagem". Role checks live in `SecurityConfig` (the filter chain), which runs before the `WriteGate`. A banned plain `STUDENT` calling `POST /categories` or `PUT /moderation/users/{sub}/ban` gets 403 `forbidden`, not `user_banned`. The result is still 403 and nothing is written, but the `code` differs from the plan's Surface table. `WriteGateCoverageTest` hides this because it gives the banned caller both roles. Either state the exception in the plan or add a test for it.
2. **Banimento has no pure policy with a unit test.** ROADMAP "Pronto quando" asks for "policies de autoria e banimento com testes unitários". Authorship is a pure `ContentPolicy` with unit tests. The ban rule lives in `WriteGate` (a one-line `if (profile.banned)`) and only `ModerationPolicy.checkCanBan` (self-ban) is unit-tested. The ban-blocks-write rule is covered by integration tests only, so the ROADMAP wording is met in spirit, not in letter.
3. **`top` pagination across pages is not stable when the clock or scores move.** `findTop` recomputes `since = now() - period` on every request and the keyset is `(score, id)`. A post that ages out of the window, or whose score changes, between two pages can be skipped or repeated. Criterion 20's guarantee is tested for `new` (insert and delete between pages) and for `top` only with static data (`FeedTopTest` line 160). Acceptable for the MVP; worth a line in the plan.
4. **Criterion 23 statement count is asserted only for `new`.** `top` shares the batch lookups by reading, but no test counts its statements, so an N+1 added only to the `top` path would pass.
5. **Race on reply versus removal.** `CommentService.create` reads the post and the parent status and then inserts, without a lock or conditional write. A comment can land under a post or parent a moderator removed in between. The votes and removals use single statements for exactly this kind of race (AD-012, AD-019); comment creation does not. Low impact: the content stays reachable and the tree is intact.
6. **Unbounded subtree load.** The comment list loads every descendant of the page's roots (`root_id IN (...)`), so one root with thousands of replies makes a large page. This is the plan's door 3 trade-off (depth is capped at 6, but width is not); noting it for Phase 3.
7. **Small documentation drift.** The plan header and Sources say "F1-S1 a F1-S7", but the criteria are split into S1..S8 (S8 = removal, taken from the ROADMAP's S7). The mapping is only visible in the wave table. Add one line saying S7 and S8 are both ROADMAP F1-S7.
8. **PATCH with an empty body from a non-author answers 403.** Criterion 14 says a body with neither field is 400. The service checks authorship first, so 403 wins for a non-author. Harmless and arguably right; not tested.

## Not verified

- No live run against a Keycloak-issued token beyond what `KeycloakLoginTest` does. The plan has no screen, so no browser check applied.
- No mutation run (changing the code was out of bounds); "would fail if wrong" is by reading each assertion.
