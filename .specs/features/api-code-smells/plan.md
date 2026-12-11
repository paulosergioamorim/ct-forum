# API code smells

**Approved**: 2026-12-10 - user: "corrija todos os code smells detectados pelo ai-memory, vá atualizando conforme corrigindo" (given as a `/goal`; the user did not review this plan before the build)
**Settled mid-build:** none
**Review:** sent at 1904541
**Fix pass:** done - the three `validation_failed` left use the factory (finding 1); each gate is its filter and `ReportPolicy` takes no bean, both brought back from `Out of scope` (finding 3); tests for the error details and titles, the period, the scheduled jobs and the single transaction of a resolution (finding 4; the read-only transaction of the export stays untested: only a concurrent write would show it); unused import removed (finding 5); the memory page rewritten (finding 2)

## Problem

The review of 2026-12-08 (`notes/api-code-smells-2026-12-08.md`, ai-memory) left open, in `packages/api`: two cuts of lines (4 and 5), duplicated code, pieces that exist only for the shape AD-047 asks, and smaller inconsistencies. Each change to one of these rules has to be made in more than one place, or is written in a different way from its neighbour. The list is quoted in `request.md`.

When this ships each item of the list is either gone or has a written reason to stay. No route, status, response body or stored data changes.

## Shape

This reuses `ContentPolicy.requireActive`, `ModerationService.removePost/removeComment`, `PostService`/`CommentService.removeByModerator` and the top-level function precedent of AD-089 instead of adding layers. The rules that could change an outcome stay in services, policies and repositories, which the unit and integration tests of `packages/api` reach, and the whole suite with `ContractArchitectureTest`, `ModularityTest` and `OpenApiContractTest` holds the behaviour.

1. request -> controllers and security filters (exists) - read the token and the path in one way each
2. services (exists) - raise errors through the factories of `ApiException` (door 1) and ask `ContentPolicy` whether content is active
3. `ModerationService` (exists) - the one place that removes content and records the action, for the moderation route and for the report queue; it calls `PostService`/`CommentService` (exists) directly (door 2)
4. repositories (exists), plus `ReportRepository` (new) - counts come back as projections
5. out: the same responses

```mermaid
flowchart LR
    C["1. controllers and security filters (exists)"] --> S["2. services (exists): ApiException (door 1), ContentPolicy (exists)"]
    Q["report queue (exists)"] --> M["3. ModerationService (exists)"]
    S --> M
    M --> P["PostService (exists), CommentService (exists) (door 2)"]
    S --> R["4. repositories (exists), ReportRepository (new)"]
    R --> O["5. same responses"]
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nothing changes meaning |
| contracts between units | `ContentModerationService` is removed; `RequestPaths` becomes the function `routedPath`; `ProblemWriter.write` takes an optional title (doors 1-3) |
| stored data | nothing to migrate |
| readers | none: `openapi.json` does not change |

Data: none - no table or column changes.

## Surface

None - nothing consumed outside: no route, parameter, status or response changes.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. factories of the repeated errors | `ApiException.validation(detail)`, `.contentRemoved()`, `.postNotFound()`, `.commentNotFound()` in the companion; `shared.ApiException$Companion` joins the exceptions of AD-047 | a helper per unit: it keeps one copy per unit, which is the smell |
| 2. no pass-through contract for removal | `moderation` calls `PostService.removeByModerator` and `CommentService.removeByModerator` | keeping `ContentModerationService`: an interface and a class that only forward |
| 4. a gate is a filter | `interface WriteGate : Filter`, the class in `internal` is the `@Component`; `SecurityConfig` disables its servlet registration | `fun filter()` on the interface: a factory class per gate, which is the ceremony of the list |
| 3. a pure function of a request | `fun HttpServletRequest.routedPath(): String` in the root of `shared`, in `ALLOWED_FUNCTIONS` | interface + bean (`RequestPaths`): the user already chose the function over it for `limitOf` and `nextCursor` (AD-089) |

- Nothing else in this change is hard to reverse

## Criteria

### S1: one way to refuse and to ask whether content is active (P1)

Duplication of `ApiException`, `requireActive`, "is active" and the two small inconsistencies of the post response.

**Acceptance Criteria**

1. The system SHALL build `validation_failed`, `content_removed`, `post_not_found` and `comment_not_found` only in the factories of `ApiException`, with the same status, code and detail as before
2. WHEN a vote is cast or withdrawn on content that is not `ACTIVE` THEN the system SHALL answer 409 `content_removed` through `ContentPolicy.requireActive`
3. The system SHALL ask whether content is visible or active only through `ContentPolicy`, `NotificationService` included
4. The system SHALL read the id of a post in `toResponse` with `getId()`, and the KDoc of `SearchResult` SHALL say when `author` is null instead of that it is always present

### S2: moderation removes in one place (P1)

**Acceptance Criteria**

5. WHEN a case is resolved `ACTIONED` THEN the system SHALL remove the target and record the action through `ModerationService`, in the same transaction
   - a target already removed → 409 `content_removed` and the case stays `OPEN`
6. The system SHALL have no `ContentModerationService`, and `ReportPolicy` SHALL take no `ContentPolicy`
7. The system SHALL keep the queries of the table `report` in `ReportRepository` and those of `report_case`, the two queue pages included, in `ReportCaseRepository`

### S3: courses and export (P2)

**Acceptance Criteria**

8. IF a course is created or renamed with a name another course has, in any case of letters, THEN the system SHALL answer 409 `course_name_taken`, with no pre-check query
9. The system SHALL build the export in `ExportService`, with no `AccountData` or `HeldData`, reading in one read-only transaction
10. The system SHALL take each `ExportSection.field` from the property of `AccountExportResponse` it describes, so a rename does not compile apart

### S4: typed period and counts (P2)

**Acceptance Criteria**

11. The system SHALL parse `period` into `FeedPeriod` as `sort` is parsed into `FeedSort`
    - absent → `week`; `year` or empty → 400 `validation_failed` "period must be one of day, week, month, all."
12. The system SHALL read the comment and file counts as typed projections, with no `Array<Any>` and no cast

### S5: web and wiring (P2)

**Acceptance Criteria**

13. The system SHALL receive the token in controllers only as `@AuthenticationPrincipal jwt: Jwt`; the security filters keep `SecurityContextHolder`, which is the only way a filter has
14. IF `PATCH /me` sends neither `nickname` nor `courseId` THEN the service SHALL answer 400 `validation_failed` "Send a nickname, a courseId, or both."
15. WHEN a problem is written outside MVC without a title THEN the system SHALL use the reason phrase of the status
16. The system SHALL turn on scheduling in one `SchedulingConfig`
17. The system SHALL decide by path in the filters through `routedPath`, with no `RequestPaths` bean
18. The system SHALL have each gate be its filter, with no factory class, run by the security chain only

### S6: mentions where they are resolved (P2)

**Acceptance Criteria**

19. The system SHALL hold the reading and the limit of mentions in `MentionsImpl`, and `ContentPolicy` SHALL hold none of them
    - the unit tests of mentions assert the same values as before

## Out of scope

| Excluded | Why |
| --- | --- |
| the pre-check of `CategoryServiceImpl` | it decides that the name error comes before the slug one |
| the notification preview cut twice | not a smell: criterion 6 of `notificacao-mencao` |
| Hibernate associations | the user decided: no exception |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| `SearchResult.author` | stays nullable, the KDoc is corrected | an account erased between the search and the author batch has no profile; a non-null type would turn that into a 500 | n |
| order of two bad parameters | an unknown `period` is refused before a bad `limit` | both are 400 `validation_failed`; `sort` already behaves so | n |
| `ReportCaseRepository` split | the queue pages stay with the cases | they join both tables and are pages of cases | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

None - the product matches the source

## Sources

- `.specs/features/api-code-smells/request.md` - the goal and the open items of the note
