# API feed sentinel

**Approved**: 2026-12-09 - user: "aprovado, implementa"
**Settled mid-build:** none
**Review:** sent at 33ebad0
**Fix pass:** done - added tests that page the all-categories top (ties, negative score, day period) and hot feeds (review point 2); kept the hand-written EXPLAIN SQL of PostFeedPlanTest (point 1): Hibernate's generated text is not reachable from a test without coupling to it, and the keyset predicate is the same as every later page; the 5-post and 4-post paging examples stay covered by the 45/20 and 20/20 tests (point 3)

## Problem

`PostRepository` has 12 methods to read the feed: for each of `new`, `top` and `hot`, a query over one category and one over every category, each in two versions, one for the first page and one "after the keyset of the last item sent". The two versions of a query differ only in the keyset predicate, and `PostServiceImpl` carries the matching branches (`before == null`, `after == null`) in `findNew`, `findTop` and `findHot`, four `when` arms each. The search and the report queue already read their first page with a sentinel keyset (`Double.MAX_VALUE`, `UUID(-1, -1)`) and have one query each. A new feed order copies the whole set again. Evidence: `PostRepository.kt` at HEAD `0a37fe8` (12 `Slice<Post>` methods) and item 1 of "Maiores cortes de LOC" in `notes/api-code-smells-2026-12-08.md`.

When this ships the feed has 6 repository methods, one per order and scope, and the service does not branch on whether a cursor was sent. No route, status or response changes.

## Shape

This reuses the sentinel keyset of the search and the report queue, and keeps the category and the all-categories queries apart, as the note recommends, so each category query keeps its `post_category_*_idx`. The rules that change an outcome (which posts a page holds, their order, whether a next page exists) run in the repository queries and `PostServiceImpl`, reached by `PostServiceFeedNewTest`, `PostServiceFeedTopTest`, `PostServiceFeedHotTest` and `PostServiceFeedAllTest`.

1. client sends `sort`, `period`, `categoryId`, `cursor`, `limit` -> `PostController` (exists) - hands them to the service
2. `PostServiceImpl` (exists) - decodes `cursor` with `Cursor` (exists), or takes the sentinel keyset of the order when none was sent
3. `PostServiceImpl` -> `PostRepository` (exists) - one query: the category one when `categoryId` is given, the all-categories one when it is not, both "after the keyset"
4. `PostServiceImpl` (exists) - maps the `Slice<Post>` and builds `nextCursor` as today
5. out: `CursorPage<PostSummary>` as today

```mermaid
sequenceDiagram
    participant C as Client
    participant P as PostController
    participant S as PostServiceImpl
    participant R as PostRepository
    C->>P: 1. sort, period, categoryId, cursor, limit
    P->>S: 1. feed(...)
    S->>S: 2. decode cursor, or the sentinel keyset
    S->>R: 3. find...After(keyset, page)
    R-->>S: Slice of posts
    S-->>C: 4-5. CursorPage of summaries
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nothing changes meaning: "first page" is now "after a keyset larger than any row" |
| repositories | `findByCategoryIdAndStatusOrderByIdDesc`, `findTop`, `findHot`, `findByStatusOrderByIdDesc`, `findTopOfAll` and `findHotOfAll` (the first-page versions) are removed; the six "after" versions stay and serve every page |
| stored data | nothing to migrate; no index changes |
| readers | none: the response is the same |

Data: none - queries only.

## Surface

None - nothing consumed outside: no route, parameter, status or response changes.

## Landing

None - the sentinel values are constants of the service (`UUID(-1, -1)`, `Int.MAX_VALUE`, `Double.MAX_VALUE`) and can change in a refactor; no schema, contract or index changes.

- Nothing else in this change is hard to reverse

## Criteria

### S1: the `new` feed has one query per scope (P1)

The thinnest order: the keyset is the id alone. `findByCategoryIdAndStatusOrderByIdDesc` and `findByStatusOrderByIdDesc` go.

**Acceptance Criteria**

1. WHEN a client pages `GET /api/v1/posts` with `sort=new`, with or without `categoryId`, sending back each `nextCursor` THEN the system SHALL return every post once, newest first, as today
   - 5 posts, `limit=2` → pages of 2, 2, 1, the last with `nextCursor: null`; 4 posts, `limit=2` → 2, 2 and `nextCursor: null` on the second
2. WHEN no `cursor` is sent THEN the system SHALL answer the first page with the same posts as before this change, in a category and over every category
   - the newest post is first; a post removed or deleted is not in the page
3. The system SHALL read a page of the `new` feed with one repository method per scope (category, all categories), and `PostServiceImpl.findNew` SHALL have no branch on whether a cursor was sent
4. WHEN the first page of the `new` feed of a category is read THEN the statement SHALL be answered from `post_category_new_idx` in index order, with no sort step
   - the plan of the query with a sentinel keyset (`EXPLAIN` on the same SQL with sequential scans disabled, in a test) names `post_category_new_idx` and has no `Sort` node

### S2: the `top` feed has one query per scope (P1)

The keyset is `(score, id)`, and the period still bounds `created_at`. `findTop` and `findTopOfAll` go.

**Acceptance Criteria**

5. WHEN a client pages the `top` feed, with or without `categoryId` and for each `period`, sending back each `nextCursor` THEN the system SHALL return every post once, by score descending and then newest first, as today
   - three posts with the same score are paged 2, 1 in id order; `period=day` keeps only posts of the last 24 hours on every page
6. WHEN no `cursor` is sent THEN the system SHALL answer the first page as before this change
   - a post with a negative score is on the first page and after one with score 0
7. The system SHALL read a page of the `top` feed with one repository method per scope, and `PostServiceImpl.findTop` SHALL have no branch on whether a cursor was sent
8. WHEN the first page of the `top` feed of a category is read THEN the statement SHALL be answered from `post_category_top_idx` in index order, with no sort step (checked as in criterion 4)

### S3: the `hot` feed has one query per scope (P1)

The keyset is `(hot_rank, id)`. `findHot` and `findHotOfAll` go.

**Acceptance Criteria**

9. WHEN a client pages the `hot` feed, with or without `categoryId`, sending back each `nextCursor` THEN the system SHALL return every post once, by `hot_rank` descending and then newest first, as today
   - `limit=2` over 5 posts → 2, 2, 1; `nextCursor: null` on the last
10. WHEN no `cursor` is sent THEN the system SHALL answer the first page as before this change
11. The system SHALL read a page of the `hot` feed with one repository method per scope, `PostServiceImpl.findHot` SHALL have no branch on whether a cursor was sent, and `PostRepository` SHALL have 6 feed methods in all
12. WHEN the first page of the `hot` feed of a category is read THEN the statement SHALL be answered from `post_category_hot_idx` in index order, with no sort step (checked as in criterion 4)
13. The system SHALL cost the same number of statements for a page of 20 posts as for a page of 1, in every order, as `PostServiceFeed*Test` assert today

## Out of scope

| Excluded | Why |
| --- | --- |
| making `categoryId` optional in the queries (3 methods) | the `OR` over `category_id` can lose `post_category_*_idx`; the user confirmed 6 |
| a Strategy per `sort` | two `when` over a closed enum do not justify it; revisit with a fourth order |
| an index for the all-categories `top` and `hot` feeds | they have none today and the sentinel does not change that; its own change |
| `period` as an enum, the `List<Array<Any>>` of `countCommentsOf` | other smells of the same note |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Six methods, category and all-categories kept apart | as the note says | user: "Confirmo os 6" | y |
| The sentinel keyset admits every row | `UUID(-1, -1)`, `Int.MAX_VALUE` and `Double.MAX_VALUE`, the same as the notifications, the search and the queue | `score` is an `int`, `hot_rank` a finite `float8`, and ids are UUID v7, so no row reaches the sentinel | n |
| The plan of the sentinel query keeps the index order | checked by criteria 4, 8 and 12 | the `OR` of the keyset already runs on every page after the first, so only the first page changes | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source

## Sources

- `.specs/features/api-feed-sentinel/request.md` - the user's message and the note it points to
- `notes/api-code-smells-2026-12-08.md` (ai-memory), item 1 of "Maiores cortes de LOC"
