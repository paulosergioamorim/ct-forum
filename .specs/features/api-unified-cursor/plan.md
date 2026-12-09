# API unified cursor

**Approved**: 2026-12-08 - user: "aprovado, implementa"
**Settled mid-build:** none
**Review:** sent at c8ff807
**Fix pass:** done - the cursor of the next page is a local `val` in `CommentServiceImpl` and `NotificationService` (the formatter had wrapped the inline `if`); the search test also refuses a `new:` cursor (criterion 5). Kept as is, with reason: `toIntOrNull`/`toDoubleOrNull` accept `+3` or `1.0f`, which decode to valid numbers and give a correct page, never a 500

## Problem

The API has three implementations of the same opaque pagination cursor, and each one repeats the same code: `FeedCursor` (`content.post.internal`, four encode/decode pairs: `new`, `top`, `hot`, `search`), `ReportCursor` (`moderation.internal`, two: open and resolved) and `IdCursor`/`IdCursorImpl` (`shared`, used by comments and notifications). Each has its own base64url call, its own copy of `UUID_PATTERN` or an equivalent check, its own `invalid_cursor` error, and its own regex for numbers. A new paginated list copies a fourth one. AD-017 already said "extract a shared helper if a third one appears"; there are now three. Evidence: `FeedCursor.kt`, `ReportCursor.kt` and `IdCursorImpl.kt` each hold `Base64.getUrlEncoder().withoutPadding()` and `ApiException(BAD_REQUEST, "invalid_cursor", ...)`.

When this ships there is one codec for every cursor of the API, and a new list adds a kind instead of a class. No route, status or error code changes. A cursor issued before the deploy stops being accepted (400 `invalid_cursor`).

## Shape

This reuses the `IdCursor` slot in `shared` (the contract every module already may depend on) instead of adding a fourth class. The rules that change an outcome (which cursor a list accepts, the 400 for a malformed one) run in the codec in `shared.internal` and in the services that call it, both reached by the existing `*ControllerTest` and `*ServiceTest` suites and by a new unit test of the codec.

1. client sends `cursor` -> the controller of each list (exists) - hands the text to its service
2. service -> `Cursor` contract in `shared` (door 2) - `decode(cursor, kind)` returns the values and the id, or throws 400 `invalid_cursor`
3. service (exists) - queries with the decoded keyset, reads `limit + 1` rows
4. service -> `Cursor` - `encode(kind, parts...)` of the last row when something is left
5. out: `nextCursor` in the page, as today

```mermaid
sequenceDiagram
    participant C as Client
    participant S as Service (post, comment, notification, moderation)
    participant K as Cursor (shared)
    C->>S: 1. cursor
    S->>K: 2. decode(cursor, kind)
    K-->>S: parts, or 400 invalid_cursor
    S->>S: 3. keyset query, limit + 1
    S->>K: 4. encode(kind, parts)
    S-->>C: 5. page with nextCursor
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `IdCursor` (`encode(UUID)`, `decode`) is replaced by `Cursor`; `FeedCursor` and `ReportCursor` disappear. Who calls them today: `PostServiceImpl` (feed, search), `ReportQueueService`, `CommentServiceImpl`, `NotificationService` |
| stored data | nothing to migrate: cursors are never stored |
| readers | the web client keeps `nextCursor` and sends it back untouched (`getNextPageParam`); it never reads inside it |
| decisions | a new `AD-NNN` supersedes the cursor text of AD-017, AD-020, AD-023 and AD-045 (the other parts of those stay) |

Data: none - cursors are computed per request and never stored.

## Surface

None - no route, parameter or status changes; `cursor` stays an opaque string, only its text changes.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. The cursor text a client holds | base64url without padding of `<kind>:<part>:<id>`, the id last: `comments:<id>`, `notifications:<id>`, `new:<id>`, `top:<score>:<id>`, `hot:<rank>:<id>`, `search:<rank>:<id>`, `open:<count>:<id>`, `resolved:<epochMicros>:<id>` | keeping each list's own text (bare id, `score:id`, `hot:rank:id`, `rank:id`, `count:id`): a `top`, a `search` and a `count` cursor are all `number:uuid`, so a list accepts the cursor of another one and returns a wrong page instead of 400 |
| 2. The contract other modules call | `interface Cursor { fun encode(kind: Enum<*>, vararg parts: Any): String; fun decode(cursor: String, kind: Enum<*>, values: Int): DecodedCursor; fun invalid(): ApiException }` (`values` is how many keyset values sit before the id, 0 for a list paged by id alone; `invalid()` joins the contract in S2, when a caller first needs it, because a contract function nobody calls is refused by `ContractArchitectureTest`) and `data class DecodedCursor(val values: List<String>, val id: UUID)` in `shared`, implemented by `shared.internal.CursorImpl`; the text of the kind is `kind.name.lowercase()`, the id is always the last part and is checked as a canonical UUID by `decode`. Each list passes an enum its module owns: `FeedSort` (`new`, `top`, `hot`), `CaseStatus` (`open`, `resolved`) and a one-entry enum beside the service for search, comments and notifications. A caller converts a number with `toIntOrNull() ?: throw cursors.invalid()` | `kind: String`: a typo (`"tpo"`) compiles and fails as a 400 in production, and `encode` and `decode` repeat the same text with nothing tying them; `String` constants per module: removes the repeated text but a wrong constant still compiles; one enum in `shared` listing every list: `shared` would know the lists of the other modules; one decoder per type (`decodeId`, `decodeInt`, `decodeDouble`...): a root interface that grows with every new list |

- Nothing else in this change is hard to reverse

## Criteria

### S1: comments and notifications paginate with the shared cursor (P1)

The two lists that carry only an id switch to `Cursor`, and `IdCursor`/`IdCursorImpl` are gone. This puts the contract in real use before the harder keysets.

**Acceptance Criteria**

1. WHEN a client sends back the `nextCursor` of `GET /api/v1/posts/{postId}/comments` or `GET /api/v1/notifications` THEN the system SHALL answer the page that follows the last item, with the same order and size as today
2. IF the `cursor` of one of these lists is not base64url, is not of that list's kind, or ends in something that is not a UUID THEN the system SHALL answer 400 `invalid_cursor`
   - `%%%` → 400; the cursor of the other list → 400; a feed `top:3:<uuid>` → 400; the bare-UUID cursor of the old format → 400; a valid `comments:<uuid>` → 200
3. The system SHALL have one `Cursor` implementation (`shared.internal.CursorImpl`) that encodes and decodes the text of door 1, and `shared.IdCursor` and `shared.internal.IdCursorImpl` SHALL no longer exist
   - a unit test of the codec: encode then decode returns the same values and id; `1-1-1-1-1` as the id → 400; `a:b` with a part holding `:` is refused on encode, not silently split; the kind is written as `kind.name.lowercase()`, so `FeedSort.TOP` reads `top`

### S2: the feed and the search use the shared cursor (P1)

**Acceptance Criteria**

4. WHEN a client pages `GET /api/v1/posts` with `sort` `new`, `top` or `hot`, or `GET /api/v1/posts/search`, sending back each `nextCursor` THEN the system SHALL return every post once and in the order of the first page, as today
5. IF the cursor sent is of another kind than the one the request needs THEN the system SHALL answer 400 `invalid_cursor` (AD-045: a `top` cursor is not accepted by `hot`)
   - a `top` cursor on `sort=hot` → 400; a `hot` cursor on `sort=new` → 400; a search cursor on the feed → 400; a feed cursor on `/posts/search` → 400
6. IF the number of a keyset cursor is not valid for its kind THEN the system SHALL answer 400 `invalid_cursor` and never 500
   - `top` score `-3` → accepted; `top` score `abc` → 400; `top` score `99999999999` (past `Int`) → 400; `hot` rank `NaN` or `Infinity` → 400; `search` rank `1.5E-7` → accepted
7. WHEN no `cursor` is sent THEN the system SHALL answer the first page, as today

### S3: the report queue uses the shared cursor (P1)

`FeedCursor` and `ReportCursor` are gone after this slice.

**Acceptance Criteria**

8. WHEN a moderator pages `GET /api/v1/moderation/reports` with `status` `OPEN` or `RESOLVED`, sending back each `nextCursor` THEN the system SHALL return every case once, as today
9. IF the cursor of the queue is of the other status, of another list, malformed or has a count or time that is not a number THEN the system SHALL answer 400 `invalid_cursor`
   - an `open:` cursor on `status=RESOLVED` → 400; `open:abc:<uuid>` → 400; `open:99999999999999999999:<uuid>` → 400 (past `Long`)
10. The system SHALL have no `FeedCursor` and no `ReportCursor`, and a cursor of the old format of any list SHALL be answered with 400 `invalid_cursor`

## Out of scope

| Excluded | Why |
| --- | --- |
| the sentinel for the first page of the feed (fewer repository methods) | another smell of the same review (item 1), its own change |
| a shared `limit` validation and "read size + 1" helper | another smell (item 3) |
| any change in the web client | it treats `nextCursor` as opaque |
| keeping cursors issued before the deploy alive | the user allowed the format to change |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| The cursor text may change | one format with the kind first (door 1) | user: "Pode mudar" | y |
| The kind is an `Enum<*>` of the module that owns the list | enums that exist (`FeedSort`, `CaseStatus`) plus one-entry enums for search, comments and notifications (door 2) | user: "A, pode atualizar o plano" after seeing `Enum<*>` and `String` side by side | y |
| A client in the middle of a list at deploy time gets 400 `invalid_cursor` on its next page and restarts the list | accepted | the forum has no production traffic yet and the web reloads the list on an error | n |
| Each list accepts only its own kind, also for comments and notifications, which accept each other's cursor today | stricter | a wrong cursor is a client bug, and the check costs nothing | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source

## Sources

- `.specs/features/api-unified-cursor/request.md` - binding - the request
- AD-017, AD-020, AD-023, AD-045 - binding - the cursors this unifies; their text parts are superseded by the new AD
