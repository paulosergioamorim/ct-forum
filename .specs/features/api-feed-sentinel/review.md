# Review: api-feed-sentinel

Scope: commits ee88f82, 9f20c18, 33ebad0 (after 0a37fe8), nothing uncommitted. Ran `./gradlew test --tests '*Post*'` in packages/api: BUILD SUCCESSFUL (includes PostServiceFeed{New,Top,Hot,All}Test and PostFeedPlanTest).

## Verdict

The behaviour is implemented and correct. No blocking problem. The tests that guard the new rules are weaker than the plan implies in three places (below), none of which hides a bug I could find.

## Request, sentence by sentence

- "PostRepository com 12 métodos de feed ... caem para 6": met. PostRepository now has exactly 6 feed methods (`findByCategoryIdAndStatusAndIdLessThanOrderByIdDesc`, `findTopAfter`, `findHotAfter`, `findByStatusAndIdLessThanOrderByIdDesc`, `findTopOfAllAfter`, `findHotOfAllAfter`). The six first-page methods are gone and nothing else references them (grep).
- Sentinel `UUID(-1,-1)`, `Int.MAX_VALUE`, `Double.MAX_VALUE`: met, in PostServiceImpl (`FIRST_PAGE_ID`, `Int.MAX_VALUE to`, `Double.MAX_VALUE to`). Postgres compares uuid bytewise unsigned, so ffffffff-... is above every UUID v7. `score` is int and `hot_rank` a finite float8, so the sentinel admits every row.
- Category not optional (kept as 2 scopes): met.
- Service loses the `before == null` / `after == null` branches: met. `findNew`, `findTop`, `findHot` now branch only on `categoryId == null`.
- "os índices devem ser checados com EXPLAIN": done by the new PostFeedPlanTest (see problem 1).
- No route, status or response change: met (diff touches only repository, service, one new test).

## Spec criteria and their tests

| Criteria | Test | Would it fail if the rule were wrong? |
| --- | --- | --- |
| 1, 2, 3 (new, category) | FeedNewTest "45 posts ... 20, 20, 5", "fits exactly", "deletion between pages", "deleted and removed" | Yes: a wrong sentinel or predicate empties or skips page 1. Criterion 3 (no branch) is structural, checked by reading the code. |
| 1, 2 (new, all categories) | FeedAllTest "criterion 1" x2 | Partly. Order and removed/deleted are asserted; the exact 5 posts / limit 2 -> 2,2,1 case is not. |
| 5, 6 (top, category) | FeedTopTest "orders by score ... negative", "criterion 20 pages ... ties", period tests | Yes for order, ties and negative score on page 1. "period=day on every page" is only tested on a single unpaged call. |
| 5, 6 (top, all categories) | FeedAllTest "top and hot also run without a category" | Weak, see problem 2. |
| 9, 10 (hot, category) | FeedHotTest ranking, 45-post paging with ties, later pages | Yes. |
| 9, 10 (hot, all categories) | same FeedAllTest test | Weak, see problem 2. |
| 4, 8, 12 (index, no Sort) | PostFeedPlanTest (3 tests) | Would fail if the index were unusable or a Sort appeared for that SQL; see problem 1. |
| 13 (constant statements) | the existing "costs the same statements" tests in New/Top/Hot/All | Yes, unchanged and passing. |

## Problems

1. Plan test checks a hand-written copy of the SQL, not the statement the repository runs (PostFeedPlanTest.kt). The SQL is typed by hand ('ACTIVE' literal, `created_at >= now()`, literal keyset, no bind parameters), against an empty, un-analyzed table with `enable_seqscan = off`. If someone changes the JPQL in PostRepository (predicate, ORDER BY), the plan test still passes. Criteria 4, 8, 12 are therefore proved for the SQL the author expects Hibernate to generate, not for the real one. Severity: medium (the guard can go stale silently). Also the plan with bind parameters (generic vs custom plan) is not exercised.
2. All-categories `top` and `hot` first pages are only asserted `isNotEmpty` (FeedAllTest "top and hot also run without a category"). A wrong order or a wrong period filter on the first page of those two queries would not fail any test; paging across several pages without a category is also not asserted for top/hot. These are the two repository methods changed with no ordering test. Severity: low to medium, criteria 5, 6, 9, 10 "with or without categoryId".
3. Criterion 1 examples (5 posts limit 2 -> 2,2,1; 4 posts limit 2 -> 2,2 with null cursor) are covered with 45/20 and 20/20 instead; equivalent in effect. Criterion 5 "period=day keeps only the last 24 hours on every page" has no paged test. Severity: low.

## Other notes

- Assumptions marked "n" in the plan (sentinel admits every row; plan keeps index order) are checked: the first by reasoning above and by the passing paging tests, the second only by problem 1's test.
- The all-categories top/hot queries have no index (out of scope per plan), so no EXPLAIN check is expected for them.
- Review status line in plan.md ("sent at 33ebad0") is consistent with the git log.
