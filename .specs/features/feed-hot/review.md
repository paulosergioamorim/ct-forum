# Review: feed-hot

Scope: `b73a2ed..c657a75` plus the uncommitted `Review:` line in `plan.md`.

## Verdict

The behaviour is implemented and I found no functional bug: criteria 1-12, both doors, the Surface row
and assumption 118 (ROADMAP item removed, AD-045 supersedes AD-034) match the code. The problems are in
the tests: three rules the spec names can be broken with `FeedHotTest` still green (findings 1-3).
One smaller test gap and one performance limitation follow.

## How it was checked

- `./gradlew build --rerun-tasks` in `packages/api`: successful, 433 tests, 0 failures, 0 skipped
  (13 in `FeedHotTest`).
- Mutations in a throwaway copy of `packages/` in the session scratchpad, running `FeedHotTest` per mutant.
- A temporary probe test, only in that copy: 80 posts with mixed scores and dates (negative ranks, ranks
  near zero that serialize in E notation, 1 microsecond apart), paged with `limit` 1, 3 and 50. Every walk
  matched `ORDER BY hot_rank DESC, id DESC`. Also: no token gives 401, unknown category gives 404
  `category_not_found`, and `PUT`/`DELETE` of a vote recompute `hot_rank`.
- A throwaway `postgres:18-alpine` container (removed afterwards): all earlier migrations, 150,000 posts,
  then V27. Every existing row got `hot_rank`, none differing from the formula by more than 1e-9; a score
  `UPDATE` recomputed it; `EXPLAIN ANALYZE` for finding 5.
- No screen and no captures, so no visual comparison. The compose stack was not used or changed.

## The request, sentence by sentence

- "implementar ordenação hot": done. `sort=hot` orders and paginates; the 501, the `not_implemented`
  code and its OpenAPI entry are gone.
- "qual a diferença para o new e top": a question, answered by explanation rather than code. The repository
  only holds the short version in `plan.md` (Problem): `new` is by date, `top` by score inside a window,
  `hot` combines votes and age. I could not see the conversation, so I cannot confirm what the user was told.
- "e como ficaria no código": covered by the implementation (V27, `PostRepository.findHot`/`findHotAfter`,
  `PostService.findHot`, `FeedCursor.encodeHot`/`decodeHot`). Same caveat about the spoken explanation.

## Rules and their tests

| Criterion / door | Would the test fail if the rule were wrong? |
| --- | --- |
| 1 formula | Partly. Natural log and a missing sign fail. The time weight is only loosely bounded (finding 2). |
| 2 negative sinks; -1, 0, 1 tie | Sinking: yes. The tie: no (finding 1). |
| 3 tie, higher `id` first | Yes, the 45-post test expects reversed creation order inside each age. |
| 4 votes drive the order | Yes (by reading): without the vote effect all three tie and come out reversed. |
| 5 `period` has no effect | Yes (by reading): the 40-day post would drop out of `day`, `week` and `month`. |
| 6 bad `period`/`limit` | Yes (by reading), validation shared by all sorts. |
| 7 only `ACTIVE`, only this category | First page: yes (by reading). Later pages: status no (finding 3); category was caught, but only through posts other tests left in the shared database. |
| 8 pagination | Yes. Removing the tie branch of the keyset fails it. `limit=7` puts ties across boundaries; with `limit=20` both boundaries fall between age groups. |
| 9 null cursor, empty category | Yes (by reading). |
| 10 non-`hot` cursor is 400 | Yes (by reading): `new`, `top`, garbage, non-finite ranks. |
| 11 `hot` cursor on `new`/`top` | Yes (by reading). |
| 12 constant statement count | Yes (by reading): 20 distinct authors, exact count 4 for both sizes. |
| Door 1 generated column and index | Column behaviour is covered through ordering; the literal epoch is not (finding 4). Index not tested. |
| Door 2 cursor `hot:<rank>:<uuid>` | The literal shape is not asserted (finding 4). |

## Findings

### 1. The "-1, 0 and 1 tie" rule (criterion 2) is not tested

Replacing `log(greatest(abs(score), 1)::float8)` in V27 with `log((abs(score) + 1)::float8)`, which ranks
-1 < 0 < 1, left all of `FeedHotTest` green. In `FeedHotTest.kt` (`criteria 2 and 3`) the posts are created
in the order `minusOne`, `zero`, `one`, so "newest id first" and "higher score first" both give
`one, zero, minusOne`. Creating them in another order (for example `one`, `zero`, `minusOne`, expecting
`minusOne, zero, one, minusTen`) would tell the two apart.

### 2. The time weight `T = 86400` (criterion 1, assumption "peso do tempo") is not pinned

Changing the divisor in V27 to `45000` (12.5 h) or to `100000` left all tests green. The three
`criterion 1` examples, which are the plan's own examples, only bound `T` to roughly 43,200-101,700 s.
A test that reads `hot_rank` for a fixed `created_at` and score, or a pair of cases close to the one-day
boundary (score 100 aged 47 h ahead of a new score 1, aged 49 h behind it), would pin it.

### 3. The `ACTIVE` filter of the second and later pages (criterion 7) is not tested

Neutralising `p.status = :status` in `findHotAfter` only (`PostRepository.kt`) left all tests green: the
criterion 7 test reads only the first page and the pagination test has no removed or deleted post. With that
regression, removed posts would reappear from page 2 on. The current query is correct.

### 4. Minor: the literal shapes of the doors are not asserted

- Changing the cursor prefix from `hot:` to `h:` in both encoder and decoder left all tests green. A test
  that decodes `nextCursor` would hold door 2.
- Changing the epoch in V27 to `2000-01-01` left all tests green. It shifts every rank equally, so order does
  not change, but it differs from door 1 and AD-045 and would shift cursors. The `hot_rank` value test of
  finding 2 would cover it.

### 5. Minor, performance: deep pages do not seek in `post_category_hot_idx`

The keyset in `findHotAfter` is written as `hot_rank < :rank OR (hot_rank = :rank AND id < :id)`. Postgres
uses only `category_id` as index condition and filters the rest. On the throwaway database (50,000 posts in
the category), a page after position 40,000: `Rows Removed by Filter: 40001`, about 38,000 buffers, 11.9 ms.
The row comparison `(hot_rank, id) < (:rank, :id)` gave an index condition, 22 buffers, 0.08 ms. The first
page is fine (index scan, 5 buffers). No criterion asks for this, and `findTopAfter` is written the same way
(the plan says to reuse it), so it is not a departure from the spec; the cost grows with page depth.
