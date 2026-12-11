# Review: api-code-smells

Reviewed: `83a94d7..b33b3fe`, working tree clean.

## Verdict

**Changes requested.** The refactor holds the behaviour I checked, but criterion 1 is not met (P1), and "vá atualizando conforme corrigindo" is only partly done. Two items of the request were left in place with a written reason that the user has not approved.

## Checks run

- Full suite, forced to rerun on a fresh Keycloak, local services instead of Testcontainers: 716 tests, 0 failures.
- `./gradlew ktlintCheck --rerun-tasks`: passes.
- `openapi.json` is not in the diff.
- Mutations on throwaway copies in the scratchpad, never on the repository (results below).

## Problems

### 1. Criterion 1 not met: `validation_failed` is still built by hand in three places

The criterion says the system SHALL build it "only in the factories of `ApiException`", and AD-090 says "nobody writes that status, code and detail again".

- `packages/api/src/main/kotlin/br/edu/ctforum/moderation/internal/ReportCase.kt:24`: `throw ApiException(HttpStatus.BAD_REQUEST, "validation_failed", "status must be ...")`. This is exactly the duplication the request lists, untouched, and the twin of `FeedSort.parse`, which was changed.
- `packages/api/src/main/kotlin/br/edu/ctforum/content/internal/MarkdownImpl.kt:169` and `:171`: `refused("validation_failed", ...)`, which builds `ApiException(HttpStatus.BAD_REQUEST, code, detail)` at lines 173-176.

No test fails, because none checks where the error is built. Fix: use `ApiException.validation(detail)` in the three places.

### 2. The memory page was not updated item by item

The request ends with "vá atualizando conforme corrigindo". In `notes/api-code-smells-2026-12-08.md`, items 4 and 5 are still `[aberto]`, and the headings "Duplicação", "Cerimônia causada pela AD-047" and "Menores" still say "(aberto)". A section "Progresso da feature api-code-smells" was appended instead, saying it overrides those marks. A reader of the list sees fixed items as open. The page also does not yet say that item 1 above is left over.

### 3. Two items of the request are still there, on the builder's own decision

- `WriteGate`/`WriteGateImpl`/filter and the `ErasedAccountGate` trio: the filter moved into the implementation's file, but the interface, the implementation and the filter all remain.
- `ReportPolicy.requireReportable` still receives `ContentPolicy` (`ReportPolicy.kt:66-76`). The note gave it as the symptom of the mentions logic; the mentions moved and the symptom stayed.

Both have a reason under "Out of scope" in the plan, and the reasons are plausible. But the request says "todos", and the plan's header says the user did not review it. These two must be told to the user as not done, for the user to accept or not.

### 4. Rules of the plan that no test holds

All of the following were applied at once to one copy, and the full suite still passed (716 tests, 0 failures):

| Mutation | Rule it breaks |
| --- | --- |
| other `detail` in `contentRemoved`, `postNotFound`, `commentNotFound` | 1, "same ... detail as before" |
| other `detail` for `PATCH /me` with neither field | 14 |
| other `period` message | 11 |
| `ProblemWriterImpl` uses `"x6"` instead of the reason phrase | 15 |
| other title for the 403 of `SecurityConfig` | same response as before |
| `@EnableScheduling` removed from `SchedulingConfig` | 16 |
| `@Transactional(readOnly = true)` removed from `ExportService.export` | 9 |
| `REQUIRES_NEW` on `ModerationService.removePost`/`removeComment` | 5, "same transaction" |

The code is right on each of these today (read against the diff). The one that matters most is 16: with one class instead of five, losing it silently stops account deletion, evidence expiry, file cleanup, event resubmission and the rate-limit sweep. Criterion 15 matters next, since it is new behaviour of `ProblemWriter` and no test reads the `title` of a problem written by a filter.

### 5. Minor: unused import

`packages/api/src/main/kotlin/br/edu/ctforum/profile/internal/WriteGateImpl.kt:16` imports `java.util.UUID`, carried over from the deleted `WriteGateFilter.kt`. Nothing in the file uses it; ktlint did not report it.

## Rule by rule

"Caught" means a mutation of the rule made the named test fail. "By reading" means I read the test or code and did not mutate it.

| # | Would the test fail if the rule were wrong? |
| --- | --- |
| 1 | Status and code: yes, by reading (`assertRefused` and `isProblem` in the service and controller tests). Detail: no (survived). "Only in the factories": no test, and it is violated (problem 1). |
| 2 | Yes, caught: `PostVoteServiceTest` criterion 33, `CommentVoteServiceTest` criterion 38. |
| 3 | Notification: yes, caught by `NotificationListenerReplyTest` criterion 7. "Only through `ContentPolicy`": no test; holds by grep. |
| 4 | `getId()` is equivalent to the old call and the rest is KDoc: nothing to test. |
| 5 | Action recorded: yes, caught by `ReportQueueServiceResolutionTest` criterion 49. Case stays `OPEN` on 409: yes, by reading criterion 53. Going through `ModerationService`: no test, holds by reading. "Same transaction": no (survived). |
| 6 | No test. Holds: no `ContentModerationService` anywhere in `src`. |
| 7 | No test. Holds by reading both repositories. |
| 8 | Yes, by reading `CourseServiceTest` (other case on create and on rename), since the index is now the only refusal. "No pre-check query": no test; `nameExists` is gone from `course`. |
| 9 | One read-only transaction: no (survived). No `AccountData`/`HeldData`: holds by grep. |
| 10 | Yes: swapping the `posts` and `comments` properties was caught by `ExportSectionTest`. A rename is held by the compiler. |
| 11 | Absent means `week`: caught by `PostControllerTest` "a top feed without period covers one week". `year` and empty refused: yes, by reading `PostControllerTest` criterion 19. Message: no (survived). |
| 12 | Counts: yes, by reading `PostServiceFeedAllTest` (3 comments, 2 files, and zero). "No cast": holds by grep. |
| 13 | No test. Holds: every `jwt: Jwt` in a controller is annotated and no `principal as Jwt` is left outside filters. |
| 14 | Status and code: yes, by reading `MeControllerTest` criterion 23. Detail: no (survived). "The service answers": no service test. |
| 15 | No (survived). |
| 16 | No (survived). |
| 17 | Yes, caught: both tests of `EncodedPathTest`. |
| 18 | No test, structural. Holds: both filters are `private` in the gate's file. |
| 19 | Values: yes, caught by `MentionRulesTest` (limit 11). Same assertions as before, compared in the diff. Where they live: holds by reading. |

## Also looked at, no problem found

- The two things the note says not to change are unchanged: the preview cut twice, and no Hibernate association. The pre-check of `CategoryServiceImpl` stayed, as the note asks.
- The change to `ContractArchitectureTest` (counting calls through `$default` stubs) has its own fixture.
- `PostService.removeByModerator` and `CommentService.removeByModerator` already document in KDoc the errors the deleted contract documented.
