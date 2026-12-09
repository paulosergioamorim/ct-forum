# Review: api-unified-cursor

**Verdict: the feature is implemented as asked and as specified. No blocking problem. Three minor points below.**

Checked at HEAD 043c5dd (commits after 01bc3c8, working tree clean). `./gradlew test --rerun-tasks` in packages/api: BUILD SUCCESSFUL (full suite, Testcontainers). `ktlintCheck`: passes. No screen, so no captures to compare. Nothing was changed or run against the app's data.

## Request, sentence by sentence

- "Três implementações de cursor ... repetem o mesmo base64url, o mesmo UUID_PATTERN e o mesmo invalid()": `FeedCursor.kt`, `ReportCursor.kt`, `IdCursor.kt` and `IdCursorImpl.kt` are deleted. A grep finds no remaining reference to `IdCursor`, `FeedCursor` or `ReportCursor` in code. One base64url call, one UUID check and one `invalid()` remain, in `shared/internal/CursorImpl.kt`.
- "Os cursores hot e search são idênticos, mudando só o prefixo": both go through `PostServiceImpl.decodeRank(cursor, kind)`, with kinds `FeedSort.HOT` and `SearchCursor.SEARCH`.
- "Um único Cursor.encode(vararg parts) / decode(cursor, shape) em shared cobre os três": `shared.Cursor` has `encode(kind, vararg parts)` and `decode(cursor, kind, values)`, plus `invalid()` (planned for S2). Callers: posts (new, top, hot, search), comments, notifications, report queue (open, resolved). This matches door 2 of the plan.
- AD-088 is appended to STATE.md and supersedes the cursor text of AD-017, AD-020, AD-023 and AD-045, as the plan said.

## Criteria

| # | Result | Evidence |
| --- | --- | --- |
| 1, 4, 7, 8 (paging gives the same pages) | met | the existing paging walks (e.g. `PostServiceFeedHotTest` around line 197 and 217-219, which also asserts the text starts with `hot:`) pass on the new code. No route or DTO changed. |
| 2 | met | `CommentServiceTest` and `NotificationControllerTest` send `%%%`, `abc`, an empty string, `hello`, a bare UUID, the other list's cursor and `top:3:<id>`, and expect 400 `invalid_cursor`. |
| 3 | met | `CursorTest`: round trip, `hot:1.5E-7:<id>` text, no `=` padding, `a:b` refused on encode (IllegalArgumentException). |
| 5 | met | Hot rejects new and top cursors (`PostServiceFeedHotTest` criterion 10), and a hot cursor on new or top (criterion 11). Top test rejects a search cursor on every sort. Search test rejects top and hot cursors. New test rejects top and `new:3:` cursors. |
| 6 | met | `PostServiceFeedTopTest` criterion 6: `abc`, `99999999999`, `1.5` and an empty score give 400; `-3` is accepted. Hot rejects `NaN` and `1E999` (infinite). Search rejects `Infinity` and `NaN` and accepts `1.5E-7`. |
| 9 | met | `ReportQueueServiceTest`: an open cursor on RESOLVED, `open:abc`, `open:99999999999999999999`, `open:-1`, old format and other kinds give 400 for both statuses. |
| 10 | met | The classes are gone and the old-format cursors (bare id, `5:<id>`, `score:id`) are refused in every list's test. |

## Would the tests fail if the rule were wrong?

- Kind check: `CursorTest` `assertInvalid("hot:3:<id>")` on TOP fails if the tag comparison is removed.
- Arity: `top:<id>` and `top:1:2:<id>` fail if the `values + 2` size check is removed.
- UUID shape: `1-1-1-1-1` and an uppercase UUID are refused only by the regex. `UUID.fromString("1-1-1-1-1")` alone would accept the first, so this test guards the right thing.
- Separator on encode: `a:b` expects `IllegalArgumentException`; it fails if the `require` is dropped.
- Int overflow, NaN and Infinity, and the Long overflow of the report queue each have a case that would give 500 or a wrong page if the `toIntOrNull`, `isFinite` or `toLongOrNull` guard were removed.
- Gap: criterion 5 asks for "a feed cursor on /posts/search -> 400". The search test covers top and hot feed cursors, but I did not find one with a `new:` cursor. The check is the same shared one, so this is low risk.

## Minor problems

1. `if (found.size > size)` was wrapped by the formatter into a multi-line `if (fetched.size >\n size\n) {...}` inside the `CommentPageResponse(...)` and `NotificationPage(...)` constructor calls (CommentServiceImpl, NotificationService). It passes ktlint but reads badly against the CLAUDE.md rule that each line says one thing. Naming the cursor in a local variable would fix it. Style only.
2. `decodeRank` uses `toDoubleOrNull()`, which also accepts text such as `1.0f`, `1d` or `0x1p3`, and `decodeTop` accepts `+3`. These decode to valid numbers, so there is no 500 and no wrong page. Only the canonical text the server issues is meant to come back, so this is harmless. I did not run these inputs; this comes from reading the parsing functions.
3. The one-entry enums have a trailing comma and no body (`enum class CommentCursor { COMMENTS, }`). This is allowed Kotlin and matches the plan.

## Out of scope, respected

No web or route change. The plan's `Fix pass` is still "not yet made", which is correct, since the review had not run yet.
