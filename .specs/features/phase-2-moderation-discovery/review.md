# Review - phase 2 "Moderação e descoberta"

Base b4813bf, head 7f35c40, working tree clean (no uncommitted work). Reviewer did not change code or the running app's data.

## Verdict

The feature is implemented and correct against the request and criteria 1-56. I found no functional defect. `./gradlew cleanTest build` (all tests, ktlint, OpenAPI check, Modulith/association guards) is green. The problems are test strength: three rules whose tests would not fail if the rule were wrong (P1-P3), plus smaller notes.

Throwaway work: a copy of the repo at HEAD in the scratchpad (`.../scratchpad/copy`), run with Testcontainers' own throwaway Postgres. Probes and mutations were made only there. The repository and the app's data were not touched.

## Request, sentence by sentence

| Request | Built | OK |
| --- | --- | --- |
| "busca de posts com full-text do PostgreSQL (tsvector), sem Elasticsearch" | V9 generated `search_vector` (portuguese) + GIN; `websearch_to_tsquery`; `GET /posts/search`, `ts_rank` then id, cursor `rank:id` | yes |
| "busca respeita remoções e banimentos" | removed/deleted excluded; banned authors' posts stay (the user's round-2 answer, recorded in plan Out of scope). The roadmap wording "respeita banimentos" is read as that answer | yes (documented decision) |
| "denúncias por usuários e fila de moderação" | `/posts/{id}/reports`, `/comments/{id}/reports`, `/moderation/reports` grouped by target with count, reasons, preview | yes |
| "denúncia gera item na fila com ciclo aberto -> resolvido" | `report_case` OPEN -> RESOLVED via conditional UPDATE, DISMISSED or ACTIONED (removal + `moderation_action` in one transaction; failed removal rolls back and the case stays OPEN) | yes |
| "restrição de categorias por curso (... user_profile)" | `course`, `user_profile.course_id`, `category_course`, `ContentPolicy.requireCourseAllowed`, guard called by post create, comment create, both votes; staff skip; read, edit and delete unrestricted | yes |
| "restrição por curso coberta por policy e teste" | `ContentPolicyCourseTest` (pure) + `CategoryCourseTest` | yes |
| "janela de edição (autor edita até N minutos)" | `ContentPolicy.EDIT_WINDOW` 15 min from `createdAt`, injectable `Clock`, 422 `edit_window_closed`, author/state checks first, delete free | yes |
| Round 1-3 answers (PATCH /me courseId, admin course CRUD, 4 reasons, 300 chars, 1 report per user and target, own content 403, 409 codes, details trimmed) | all present; new codes in `ProblemWriter.CODES` and OpenAPI | yes |

Extra probes (all behaved correctly, 200/400 and never 500): `allowedCourseIds` with `[null]` or a bad uuid -> 400; `courseId` bad uuid -> 400; search with `"`, `-ab`, stop word `de`, `'; drop`, `a:*`, `!!`, `((` -> 200 empty or 400 for length, no syntax errors; non-numeric `limit`/`categoryId` -> 400; queue cursor with huge counts/epochs -> 200; lowercase `reason` -> 400; blank `details` -> 204; accent-insensitive duplicate course name (`Física`/`FÍSICA`) -> 409.

## Rule by rule: would the test fail if the rule were wrong?

Strong (fails on a wrong rule): 1-6 (`ContentPolicyEditWindowTest` pins 14:59, 15:00 accepted, 15:01 rejected, ordering of not_author/content_removed; HTTP test ages rows in SQL), 8-15 (except P1), 16-24, 25-33, 34-39, 41-43 (43 and 37 force RESOLVED by SQL, ok), 44-50, 52-56. 36 uses a 2-thread barrier x5 and would fail without the partial unique index/upsert. 14 and 56 assert exact statement counts (3 and 4) equal for page of 1 and 20.

Weak:

### P1 - Criterion 7 "match in the body counts" is not tested (medium)
`SearchTest` `criterion 7 - a match in the body counts...` puts the token in the title of both posts (`"Um assunto $word"`, and `word` as title); the body of `weak` is `"sem mais nada"`. No test has a hit only in the body.
Evidence: in the scratch copy I changed V9 to `to_tsvector('portuguese', title)`; `SearchTest` and `ReportQueueTest` stayed green. Fix: publish a post whose token is only in the body and assert it is found.

### P2 - Criterion 40 test cannot fail (medium)
`ReportTest` `criterion 40` reports in `categoryId`, created with no `allowedCourseIds` (unrestricted), and the test comment says "the report never reads either". Adding a `requireCanContribute` call to the report path would still pass. Fix: restrict the category to a course the reporter lacks, then report and expect 204.

### P3 - Criterion 51 concurrency test does not prove the case-level guard (medium)
`criterion 51 - two simultaneous resolutions...` uses two `ACTIONED` requests and asserts statuses `[204, 409]` and one `moderation_action`. The second request would also get 409 (`content_removed`, from the post's own conditional UPDATE) and roll back with no case guard at all, and the test never checks the code. Evidence: in the scratch copy I removed `AND status = 'OPEN'` from `ReportCaseRepository.resolve` and the `requireOpen` call; the concurrent test stayed green, only the sequential `criterion 51 - resolving a resolved case` failed. Two simultaneous `DISMISSED` (no removal to fall back on) are untested, and that is the case the plan's "UPDATE condicional, AD-012" exists for. Fix: race two `DISMISSED`, or assert the loser's code is `report_already_resolved`.

## Smaller notes (no action needed for the verdict)

- N1: `CourseTest` criterion 20 runs `delete from course` on the shared test database; safe only because tests run sequentially, and it leaves `category_course`/`user_profile.course_id` pointing at nothing (no FK by design). Use a scoped assertion instead.
- N2: AD-022 says time rules read the `Clock`, but `PostService.create`, comment create and votes still stamp `createdAt` with `Instant.now()`. With a fixed Clock bean, `createdAt` and `now` would disagree; no test does that today.
- N3: criterion 45's 200-character truncation is tested for posts only, not for comments.
- N4: portuguese config without `unaccent`: searching `calculo` does not find `cálculo` (probed). Not in the criteria; likely the first usability complaint.
- N5: the plan header's "Fix pass" is still a placeholder, as expected before the fix pass.
