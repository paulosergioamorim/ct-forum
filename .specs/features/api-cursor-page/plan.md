# API cursor page

**Approved**: 2026-12-08 - user: "aprovado, implementa"
**Settled mid-build:** none
**Review:** sent at 2b12e7e
**Fix pass:** done - added the missing exact-fit tests: the search (6 hits, limit 3, no cursor on the second page) and the report queue, OPEN and RESOLVED (an even total ends on a full page of two and the walk stops). Kept as is, with reason: the default 20 is asserted on `limitOf` alone, because every service passes `limit` straight to it and a 21-row fixture per list costs more than the line it guards; `nextCursor` is `<R : Any>` because `Slice<T : Any>` requires it, so the plan's `<R>` does not compile

## Problem

Every paged list of the API repeats the same pagination code. `DEFAULT_LIMIT = 20` and `MAX_LIMIT = 50` are declared in four files (`ReportQueueService`, `CommentServiceImpl`, `NotificationService`, `PostServiceImpl`), `PostController` hardcodes `limit ?: 20`, and the check "limit must be between 1 and 50" is written five times, twice by hand as an `ApiException` and twice through a local `validation(...)`. Each service asks the repository for `size + 1` rows, then does `take(size)` and `found.size > size` to know whether a next page exists. Five classes carry the same JSON, `{ items, nextCursor }`: `ReportQueuePage`, `CommentPageResponse`, `NotificationPage`, `FeedPage`, `SearchPage`, each with the same KDoc. A sixth paged list copies all of it again. Evidence: item 3 of "Maiores cortes de LOC" in `notes/api-code-smells-2026-12-08.md`, and the files above at HEAD `65e4d2f`.

When this ships there is one place that owns the limit and its error, one page type, and the "one more row" read is Spring's `Slice`, not ours. No route, status or error code changes; the page schemas in `openapi.json` get new names.

## Shape

This reuses Spring Data's `Slice<T>`/`Pageable` for the "one more row" read, and the `shared.Cursor` of AD-088 for the cursor text, instead of repeating the loop. The rules that change an outcome (the limit bounds, which rows a page holds, whether a next page exists) run in the services and repositories, reached by the existing `*ServiceTest` and `*ControllerTest` suites and by a unit test of the two functions in `shared`.

1. client sends `limit` and `cursor` -> the controller of each list (exists) - hands both to its service
2. service -> `limitOf(limit)` in `shared` (door 2) - the size, or 400 `validation_failed`
3. service -> repository (exists) - `PageRequest.ofSize(size)`, gets a `Slice<Row>`; Spring reads `size + 1` and keeps `size`
4. service -> `Slice.nextCursor(...)` in `shared` (door 2) - the cursor of the last row kept when `hasNext()`, built by the caller's lambda with `Cursor.encode`
5. out: the page, `{ items, nextCursor }` as one shared type (door 1)

```mermaid
sequenceDiagram
    participant C as Client
    participant S as Service (post, comment, notification, moderation)
    participant L as shared (limitOf, nextCursor)
    participant R as Repository
    C->>S: 1. limit, cursor
    S->>L: 2. limitOf(limit)
    S->>R: 3. find(keyset, PageRequest.ofSize(size))
    R-->>S: Slice of rows
    S->>L: 4. slice.nextCursor { encode(kind, ...) }
    S-->>C: 5. CursorPage(items, nextCursor)
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `ReportQueuePage`, `CommentPageResponse`, `NotificationPage`, `FeedPage`, `SearchPage` become `CursorPage<T>`. Who uses them today: the five controllers, their services, the tests, and the generated web client |
| stored data | nothing to migrate |
| repositories | the methods paged by `Pageable` (comments, notifications, the feed's) return `Slice<T>` instead of `List<T>`; the three native ones (`search`, `pageOpen`, `pageResolved`) lose `LIMIT :limit` and take a `Pageable` (tried in a throwaway test: a native `GROUP BY`/`HAVING` query returned `Slice<CaseRow>` with the right `content` and `hasNext`) |
| readers | the web client is generated from `openapi.json` (AD-064, AD-070): the five page schemas get new names, so its generated types, hooks and the imports of them change |
| decisions | a new `AD-NNN` records the two functions of `shared` and their entry in the AD-047 exception list |

Data: none - a page is computed per request.

## Surface

No parameter, status or error changes. Each list answers `{ "items": [...], "nextCursor": string | null }` as today; only the schema name in `openapi.json` changes, as springdoc names `CursorPage<T>` (for example `CursorPagePostSummary`).

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /api/v1/posts` | `sort`, `period`, `categoryId`, `cursor`, `limit` | `CursorPage<PostSummary>` | 200, 400, 401 | any signed-in user; no token gets 401 |
| `GET /api/v1/posts/search` | `q`, `categoryId`, `cursor`, `limit` | `CursorPage<SearchResult>` | 200, 400, 401 | any signed-in user; no token gets 401 |
| `GET /api/v1/posts/{postId}/comments` | `cursor`, `limit` | `CursorPage<CommentResponse>` | 200, 400, 401, 404 | any signed-in user; no token gets 401 |
| `GET /api/v1/notifications` | `unread`, `cursor`, `limit` | `CursorPage<NotificationResponse>` | 200, 400, 401 | the signed-in user, their own; no token gets 401 |
| `GET /api/v1/moderation/reports` | `status`, `cursor`, `limit` | `CursorPage<ReportCaseResponse>` | 200, 400, 403 | moderators and admins; others 403 |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. The page type clients bind to | `data class CursorPage<T>(val items: List<T>, val nextCursor: String?)` in `shared`; the generated client names its schemas as springdoc does for each `T`, with no `@Schema(name = ...)` | keeping five classes: the same JSON copied five times, and a sixth list copies it again; naming it `Page<T>`: it collides with `org.springframework.data.domain.Page` in every import |
| 2. The functions other modules call | in the root of `shared`, as top-level functions beside `subjectId` and `isStaff` (AD-047's exceptions): `fun limitOf(limit: Int?): Int` (default `DEFAULT_LIMIT`, 400 `validation_failed` "limit must be between 1 and 50." outside `1..MAX_LIMIT`) and `fun <R> Slice<R>.nextCursor(cursorOf: (R) -> String): String?` (`if (hasNext()) cursorOf(content.last()) else null`); `const val DEFAULT_LIMIT = 20` and `MAX_LIMIT = 50` | an interface `Pagination` + `PaginationImpl` bean: the ceremony of pure functions the review of the API already lists as a smell (AD-047); a helper that also maps the items: it hides the batch loading of authors and votes inside a lambda |

- Nothing else in this change is hard to reverse

## Criteria

### S1: comments and notifications page with `CursorPage`, `limitOf` and `Slice` (P1)

The thinnest list end to end: the two lists paged by id alone, the new `shared` code, the regenerated client.

**Acceptance Criteria**

1. WHEN a client pages `GET /api/v1/posts/{postId}/comments` or `GET /api/v1/notifications`, sending back each `nextCursor` THEN the system SHALL return every item once, in the same order and with the same size as today
   - `limit=2` over 5 items → pages of 2, 2, 1, the last with `nextCursor: null`; exactly 2 items with `limit=2` → one page and `nextCursor: null`
2. IF `limit` is outside 1 to 50 THEN the system SHALL answer 400 `validation_failed` with the detail "limit must be between 1 and 50."
   - `0` → 400; `51` → 400; `-1` → 400; `1` → 200; `50` → 200; absent → 20 items at most
3. The system SHALL define `DEFAULT_LIMIT`, `MAX_LIMIT`, `limitOf` and `Slice.nextCursor` once, in the root of `shared`, and the comment and notification services SHALL declare none of them
   - a unit test: `limitOf(null)` is 20, `limitOf(50)` is 50, `limitOf(0)` and `limitOf(51)` throw 400 `validation_failed`; `nextCursor` of a slice with `hasNext()` is the lambda's value on its last row, and of a slice without it is `null` without calling the lambda
4. The comment and notification repositories SHALL return `Slice<T>` and the services SHALL not compute `size + 1` or `take(size)`
5. The system SHALL answer the two lists with `CursorPage<T>`, the schemas of `openapi.json` SHALL be regenerated (`./gradlew updateOpenApi`), and the web client SHALL be regenerated and still pass `pnpm build` and its tests
   - the JSON of a page is still `{"items": [...], "nextCursor": ...}`
6. The `shared` functions SHALL be listed as exceptions in the AD-047 rule of `packages/api/CLAUDE.md` and in `ContractArchitectureTest`, and `ContractArchitectureTest` and `ModularityTest` SHALL pass

### S2: the feed and the search page with `CursorPage` (P1)

The feed's repository methods that take `Pageable` return `Slice<Post>`; the native search loses `LIMIT :limit`.

**Acceptance Criteria**

7. WHEN a client pages `GET /api/v1/posts` with `sort` `new`, `top` or `hot`, or `GET /api/v1/posts/search`, sending back each `nextCursor` THEN the system SHALL return every post once and in the order of the first page, as today
   - `limit=2` over 5 posts, each `sort` and the search → 2, 2, 1 with the last `nextCursor: null`
8. IF `limit` of the feed or of the search is outside 1 to 50 THEN the system SHALL answer 400 `validation_failed` as in criterion 2, and WHEN it is absent THEN the system SHALL use 20 from `DEFAULT_LIMIT`, with no `limit ?: 20` in `PostController`
9. The system SHALL cost the same number of statements for a page of 20 posts as for a page of 2, as the statement-count tests of the feed and the search assert today (`PostServiceFeed*Test`, `PostServiceSearchTest`)
10. The system SHALL have `PostServiceImpl` declare no `DEFAULT_LIMIT`, `MAX_LIMIT` or `size + 1`, and `FeedPage` and `SearchPage` SHALL no longer exist

### S3: the report queue with `CursorPage` (P1)

`pageOpen` and `pageResolved` lose `LIMIT :limit` and return `Slice<CaseRow>`; the local `pageOf` goes.

**Acceptance Criteria**

11. WHEN a moderator pages `GET /api/v1/moderation/reports` with `status` `OPEN` or `RESOLVED`, sending back each `nextCursor` THEN the system SHALL return every case once, most reported first for `OPEN` and newest first for `RESOLVED`, as today
12. IF `limit` of the queue is outside 1 to 50 THEN the system SHALL answer 400 `validation_failed` as in criterion 2
13. The system SHALL cost the same number of statements for a page of 20 cases as for a page of 2 (`ReportQueueServiceTest`, criterion 56 of its plan)
14. The system SHALL have `ReportQueueService` declare no `DEFAULT_LIMIT`, `MAX_LIMIT`, `size + 1` or `pageOf`, and `ReportQueuePage`, `CommentPageResponse` and `NotificationPage` SHALL no longer exist

## Out of scope

| Excluded | Why |
| --- | --- |
| fewer feed repository methods with a sentinel cursor on the first page | item 1 of the same review, its own change |
| a repeated `ApiException(validation_failed)` outside the limit | another smell (Duplicação), its own change |
| changing the limit defaults (20, 50) or the cursor text | not asked; AD-088 holds the cursor |
| `Page<T>` of Spring Data and `PagedModel` | offset based, with a `count(*)`; not cursor based |
| `Window<T>` and `ScrollPosition` of Spring Data | keyset by derived query only; the search and the queue are native SQL |
| the stale generated `listCategoryPosts` files in `packages/web/src/api/generated` | the route was removed in `01bc3c8`; regenerating the client in S1 drops them with the rest, not a change this plan makes by hand |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| The schema names of `openapi.json` may change | named as springdoc names `CursorPage<T>` | user: "Não tem nenhum usuário ainda, tudo bem modificar o openapi" | y |
| Two functions in the root of `shared` | `limitOf` and `Slice.nextCursor`, added to the AD-047 exception list (door 2) | user chose "Duas exceções novas" over an interface + bean | y |
| The default and the maximum of `limit` stay 20 and 50 | as today in every service | not asked to change | n |
| `Slice` over a native query with `PageRequest.ofSize(n)` and the `ORDER BY` in the SQL pages correctly | the same rows as `LIMIT n + 1`, tried for the queue's `OPEN` query only | the search and the `RESOLVED` query are proved by criteria 7 and 11 | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source

## Sources

- `.specs/features/api-cursor-page/request.md` - the user's messages and the plan sketched in the conversation
- `notes/api-code-smells-2026-12-08.md` (ai-memory), item 3 of "Maiores cortes de LOC" - what the smell is
