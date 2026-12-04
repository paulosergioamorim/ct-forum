# Review: test-layout

Reviewed `6835470..c7e453e`, plus the uncommitted `**Review:**` line in `plan.md`. There is no screen and no captures.

## Verdict

**Not approved: changes needed.** The folder layout was delivered and every build is green, but the reorganization lost coverage that the base had, part of the business logic is still tested only in Controller files, and two written artifacts are wrong.

## How it was checked

- `./gradlew clean build` in the repository: BUILD SUCCESSFUL, 466 cases, 0 failed, 0 skipped.
- Each earlier slice built from a `git archive` copy in the session scratchpad: `54906ec` 435, `a90966e` 444, `61cbc75` 460, `f8dd52c` 464, `4cab745` 465, all successful. Criterion 15 holds (the first S3 commit, `7df7858`, was not built separately).
- A script compared every base test body with its destination in `map.md`: 435 base cases, 255 bodies identical, 178 changed. The changed ones were read side by side. "Identical" bodies in the notification listener files now run on a different fixture (`ServiceNotificationFixture`).
- Mutations of production code in throwaway copies of base and HEAD outside the repository (finding 1).
- `./gradlew updateOpenApi` and `./gradlew test --tests '*MeTest'` in a throwaway copy of HEAD.
- Databases were Testcontainers only. The running app and its data were not touched.

## The request, sentence by sentence

| Request | Result |
| --- | --- |
| The vertical per-module files were not good | Addressed for most modules; see finding 2 |
| Macro split into unit and integration tests | Done |
| An `integration` folder; unit tests stay flat | Done: no `unit/` folder. `content` has subfolders, as the approval asked |
| Then split by module | Done on both sides |
| In each module, one file tests the Controller, another the business logic (Service or Policy) | **Partly.** The file pairs exist, but business logic remains only in several `ControllerTest` files (finding 2) |

## Findings

### 1. High: behaviour that the base tests guarded is no longer guarded (criteria 7 and 14, "a reorganização preserva a cobertura atual")

These changes were applied together to the controllers, identically in a copy of base and a copy of HEAD:

| Mutation | Base tests that fail |
| --- | --- |
| `PostController.feed`: `period ?: "week"` becomes `"all"` | `FeedTopTest` criterion 21, default period |
| `PostController.search`: `categoryId` is not forwarded | `SearchTest` criteria 7 (accents), 8, 14 |
| `PostController.get`: viewer replaced by a random UUID | `PostVoteTest` criterion 35 |
| `PostController.feed`: viewer replaced by a random UUID | `FeedNewTest` criterion 23 |
| `CommentController.list`: `cursor` is not forwarded | `CommentTest` criterion 28 (three cases) |
| `CommentController.list`: viewer replaced by a random UUID | `CommentVoteTest` criterion 38, comment list |
| `PostVoteController`: a `-1` vote is sent as `1` | `PostVoteTest` criteria 31, 32, 35, 37 |
| `CommentVoteController`: a `-1` vote is sent as `1` | `CommentVoteTest` criterion 38 (several cases) |

Result: **base 435 cases, 20 failed. HEAD 466 cases, 0 failed.** All of these mutations survive the new suite.

Two tests claim more than they check:

- `PostServiceFeedTopTest` `criterion 21 - the default period is a week` (line 92) cannot fail for a wrong default. The helper `top()` has `period = "week"` as its own default, so `top()` and `top(period = "week")` are the same call. The real default lives in `PostController`, so by criterion 7 this case belongs in `PostControllerTest`.
- `PostControllerTest` `search answers the page shape for q, categoryId, cursor and limit` passes with `categoryId` ignored: both posts it searches are in that one category.

`PostControllerTest` `the query parameters of the feed reach the service` covers explicit `sort`, `period`, `cursor` and `limit`, not the default period. `CommentControllerTest` sends no cursor at all. No HTTP test reads a non-zero `myVote` from a post, the feed or the comment list, and none makes a successful `-1` vote.

Related, found by reading and not mutated: the JSON of notification items (`type`, `actor`, ...) and of report queue cases (`reportCount`, `reasons`, `targetType`, ...) was asserted over HTTP at base. Those assertions now read service objects (`ServiceNotificationFixture.inbox` serializes the DTO itself), and `NotificationControllerTest` and `ReportQueueControllerTest` do not assert these fields. Criterion 7 puts the JSON format in a `ControllerTest`. `OpenApiContractTest` still guards the declared schema.

### 2. High: business logic tested only in Controller files (the request; door 2; criteria 8, 9, 11, 12)

Door 2 gives order, paging, domain rules and database effects to `ServiceTest`.

| Logic | Only in | Service side |
| --- | --- | --- |
| Course rename: success, case-only rename, 404 `course_not_found`, 409 `course_name_taken` | `CourseControllerTest:106` | `CourseService.rename` is never called by a service test; `CourseServiceTest` has one case, on `create` |
| Course list in case-insensitive order | `CourseControllerTest:133` | `CourseService.list` is never called by a service test |
| Notification list: only the caller's, newest first, paging | `NotificationControllerTest:73` (criterion 4) | `NotificationServiceTest` calls `list` for read flags and statement counts, with no order or cursor case |
| Unread count includes removed content | `NotificationControllerTest:49` | no equivalent case |
| Categories ordered by name ignoring case | `CategoryControllerTest:209` | `CategoryServiceCourseTest` calls `list`, never asserts order |
| Ban records actor, target, trimmed reason, UUID v7; unban of a banned user records `UNBAN` with no reason | `ModerationControllerTest:154`, `:197` | `ModerationServiceTest` unbans only an unknown user and a user who is not banned |
| Comment edit fills `editedAt`; author delete gives `DELETED_BY_AUTHOR` and keeps the tree | `CommentControllerTest:253`, `:293` | no service case asserts `editedAt` after a successful edit |

AD-046 in `.specs/STATE.md` states the rule these files do not follow.

### 3. Medium: `map.md` has two rows swapped (criterion 14)

- Line 254 says `moderation.ReportPolicyTest` criterion 52 went to `integration.moderation.ReportQueueServiceResolutionTest`.
- Line 271 says `moderation.ReportQueueTest` criterion 52 went to `moderation.ReportPolicyTest`.

It is the reverse: `ReportPolicyTest` is unchanged, and the queue case is at `ReportQueueServiceResolutionTest:223`.

### 4. Medium: documented single-test command now fails (criterion 13)

`packages/api/CLAUDE.md:13` and `README.md:33` still give `./gradlew test --tests '*MeTest'`. `MeTest` no longer exists. Run on HEAD: `No tests found for given includes: [*MeTest](--tests filter)`, exit 1.

### 5. Low: concurrency cases lost their status assertions (criteria 6 and 14)

`twiceAtOnce` returns only `ApiException.code`. Base asserted HTTP statuses.

- `ModerationServiceTest:205` and `ReportQueueServiceResolutionTest:218` check the code but no longer the 409, although criterion 6 asks for status and code.
- `ReportQueueServiceResolutionTest:202` (two simultaneous resolutions) asserted `[204, 409]` at base. It now asserts only `results[1] != "ok"`, so a loser refused with any `ApiException`, a 400 or 404 included, passes.

## Criteria, and whether the check would fail if the rule were broken

| Criterion | Result |
| --- | --- |
| 1, 2 unit and integration placement | Met, by imports and annotations. No automated guard: a Spring test placed outside `integration` would still pass the build |
| 3 `updateOpenApi` runs the moved test | Met: exit 0, ran `integration.web.OpenApiContractTest`, `openapi.json` unchanged |
| 4 the five `ContentPolicy` files joined | Met: all cases present |
| 5 service tests call the bean | Met: no `MockMvc` in `*ServiceTest` or `NotificationListener*Test`. The named examples would fail if wrong: `PostServiceFeedHotTest` asserts exact order; `PostControllerTest` refuses `sort=HOT` |
| 6 refusals check status and `code` | Mostly: `assertRefused` checks both, and `limit=51` (`PostServiceFeedNewTest:94`) and the cross-sort cursor cases would fail if wrong. Exception: finding 5 |
| 7 outside-the-service cases stay in `ControllerTest` | **Not met**: finding 1 |
| 8, 9, 11, 12 same roles in the other modules | **Partly**: finding 2 |
| 10 listeners fired through publishing services | Met |
| 13 decision and `CLAUDE.md` | AD-046 supersedes AD-043; `CLAUDE.md` has a stale command (finding 4) |
| 14 map, no assertion removed | **Not met**: findings 1, 3, 5 |
| 15 build green with at least 435 cases | Met, see "How it was checked" |
| 16 one successful HTTP call per route | Met, by reading each controller against its `ControllerTest` files |
