# Review: api-cursor-page

Range: commits after 65e4d2f up to 2275b41; nothing uncommitted. No screen and no captures, so nothing was opened in a browser and no data or stub was needed.

## Verdict

Implemented as asked and correct. No blocking problem. Two minor test gaps and one cosmetic deviation, below.

## Evidence run

- `./gradlew test --rerun-tasks` in packages/api: BUILD SUCCESSFUL, 708 tests, 0 failures, 0 errors (Docker up, Testcontainers). `ktlintCheck`: passes.
- `pnpm test` in packages/web (it regenerates the client first): 58 files, 447 tests pass. The generated client is gitignored, so criterion 5's "regenerated" holds by construction.
- `git status` clean after both runs.

## Request, sentence by sentence

1. Helper for the repeated size+1/take/nextCursor, `DEFAULT_LIMIT`/`MAX_LIMIT` in 4 places and `limit ?: 20` in `PostController`: done. `DEFAULT_LIMIT`, `MAX_LIMIT` and `limitOf` now live once in `shared/PageLimit.kt`. The four private companions and file constants are gone, and `PostController` passes `limit` through.
2. `PageLimit` default 20, max 50, 400 `validation_failed` outside 1..50: done, with the same detail text "limit must be between 1 and 50."
3. `CursorPage<T>` replaces the five classes: done. `FeedPage`, `SearchPage`, `ReportQueuePage`, `CommentPageResponse` and `NotificationPage` no longer exist. The only grep hits for those names are the web `SearchPage` React component, which is unrelated. The five controllers return `CursorPage<...>`, and `openapi.json` is renamed to `CursorPagePostSummary` and the four others, with the same shape.
4. Repositories return `Slice<T>` and take `Pageable`: done. Comment, notification and all feed methods return `Slice`. The native `search`, `pageOpen` and `pageResolved` lost `LIMIT :limit`. No `size + 1` or `take(size)` is left in the services.
5. `Slice<R>.nextCursor(cursorOf)` in `shared`, with the caller mapping the items: done. Each service maps `content` itself.
6. The native `GROUP BY`/`HAVING` Slice experiment: the queue's OPEN and RESOLVED pages and the search work end to end in the integration suites.
7. The `openapi.json` change is allowed: done, with only schema names changed.

## Spec criteria

| Criterion | Result |
| --- | --- |
| 1 pages return each item once | met. `CommentServiceTest` exact-fit test (3 roots, limit 3 gives null cursor; limit 2 then the rest) and `NotificationControllerTest` (limit 25 over 25 gives null cursor) |
| 2 limit 400 / 20 default | met. Controller tests cover 0, -1, 51 and 50, and the service tests cover 0, -1 and 51 |
| 3 defined once, unit test | met. `PaginationTest` has 4 tests. `limitOf` (null, 1, 50, 0, -1, 51, code and detail) and `nextCursor` (with `hasNext`, and without it, where the lambda throws if called) |
| 4 Slice, no size+1 | met |
| 5 CursorPage, openapi, web | met (see above) |
| 6 AD-047 exceptions, arch tests | met. `ContractArchitectureTest` lists `CursorPageKt.nextCursor` and `PageLimitKt.limitOf`, `packages/api/CLAUDE.md` was updated, and AD-089 was added to STATE.md. Both architecture tests pass |
| 7-8 feed and search | met. `limitOf` runs first in `feed` and `search`, with the same validation order as before. The `PostController` default is gone |
| 9, 13 statement counts | met. Existing tests assert the count at 2 equals the count at 10 or 20 for the feed (hot, top, new), the search, the queue and the notifications |
| 10, 14 old classes gone, no constants left | met |
| 11-12 queue | met |

## Would the test fail if the rule were wrong

- `limitOf` bounds and default: yes. `PaginationTest` checks each boundary and the exact detail text.
- `nextCursor` null on the last page and never calling the lambda: yes.
- Comment and notification exact-fit (no cursor when the page ends exactly): yes.
- Feed "new": yes. The 45-post test checks that the 3rd page has a null cursor, and a 20-of-20 test asserts it too.
- Statement counts: yes, they would fail if the page stopped being one query.

## Problems

1. Minor, test gap. For the report queue (OPEN and RESOLVED) and the search, no test asserts a page that ends exactly on its last row, or the 2,2,1 shape with a null last cursor. `ReportQueueServiceTest.walk` loops until the cursor is null and compares to the full list. If `hasNext()` wrongly stayed true on an exact fit, the walk would only see one extra empty page and still pass. The opposite mistake (cursor always null) is caught. Suggest adding an exact-fit assertion for `pageOpen`, `pageResolved` and `search`. The native-query Slice behaviour is the plan's own unconfirmed assumption for exactly these three, and the exact-fit case is what would confirm it.
2. Minor, test gap. Criterion 2's "absent limit gives at most 20" is not asserted at the controller for comments, notifications and the queue. Only `PaginationTest` covers `limitOf(null) == 20`. The wiring from controller to `limitOf` is covered only by the 400 tests.
3. Cosmetic. `nextCursor` is declared `<R : Any>`, the plan says `<R>`. This has no effect on callers.

No problem found with the generated client, the JSON shape, or routes, statuses and error codes (unchanged).
