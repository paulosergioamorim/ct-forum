# Review: course-module

**Verdict: approved.** The request and criteria 1-7 are implemented. I found no defect that needs a fix.

Reviewed: `76f8fab..b8533aa` (one commit) plus the uncommitted tree, which is only the `**Review:**` line in `plan.md`.
No screen and no captures (API only, plan `Sources`: nothing), so no browser comparison applies.

## How it was checked

- Read the full diff of `packages/` and `STATE.md`, the new `course` sources and `ProfileServiceImpl`.
- `./gradlew build --rerun-tasks` in the worktree: successful; 494 tests, 0 failures, 0 errors, 0 skipped.
- `validate_plan.py course-module`: 0 errors, 0 warnings.
- Mutations, one probe test and `updateOpenApi` ran on a throwaway copy of `packages/` in the session scratchpad, against Testcontainers databases. No code in the repository was changed and no running app or its data was touched.

## Request, part by part

| Part | Built |
| --- | --- |
| "em uma worktree" | yes: worktree `.claude/worktrees/course-module`, branch `refactor/course-module` |
| "separe as features de Curso" | yes: entity, repository, service, controller with request type, response type, `courseNotFound()` and the course tests moved |
| "em um módulo separado de profile" | yes: top-level package `br.edu.ctforum.course`, not a slice of `profile`; contract `CourseService` in the root, the rest in `course.internal` |

`profile` still holds `courseId` (`UserProfile`, `UserProfileDto`, `PATCH /me`) and `content.category` still holds `category_course`. Both are listed in the approved plan's `Out of scope` and assumptions.

## Criteria and their tests

"Fails if wrong" was confirmed by breaking the rule in the copy and running the named test.

| # | Result | Evidence |
| --- | --- | --- |
| 1 | met | file layout: `course/CourseService.kt`; `Course`, `CourseRepository`, `CourseServiceImpl`, `CourseController`, `CourseDto`, `courseNotFound()` in `course/internal` |
| 2 | met | no course class left in `profile`; `ProfileServiceImpl` injects `CourseService`. Injecting `course.internal.CourseRepository` into it fails `ContractArchitectureTest` (internal seen by its own unit) and `ModularityTest` |
| 3 | met | neither architecture test changed; `course` imports only `shared` besides itself. Adding a dependency of `course` on `profile.ProfileService` fails `ModularityTest`; same for `content.category.CategoryService` |
| 4 | met | removing the check in `updateMe` fails `ProfileServiceTest` "criterion 22". Probe over HTTP (unknown `courseId` with a valid `nickname`): 404 `course_not_found`, then `GET /me` shows the old nickname and a null course |
| 5 | met | controller, request type, DTO and service bodies unchanged apart from package and import; course tests differ only in package and import lines. Sorting case-sensitively fails the ordering tests in `CourseServiceTest` and `CourseControllerTest` "criterion 20" |
| 6 | met | letting `/api/v1/courses` past `WriteGateFilter` fails `WriteGateCoverageTest` "a banned STUDENT gets 403 user_banned on every non-GET route" |
| 7 | met | `openapi.json` is not in the diff; the contract test passes; `updateOpenApi` on the copy produced a byte-identical file. Adding a field to `CourseDto` fails the contract test |

The existence rule both consumers now share (`requireAllExist`): letting it pass when only some ids exist fails `CategoryServiceCourseTest` "criterion 26".

The one behaviour-relevant edit, `existsById` replaced by `requireAllExist(listOf(courseId))`, keeps the same error and the same rollback.

## Records

`AD-049` is in `STATE.md`, with `AD-024`, `AD-047` and `AD-048` marked as amended by it. The unit list in `packages/api/CLAUDE.md` includes `course`.

## Problems

None that block or require a change.

Two limits of the existing guards, for information only (neither is a departure from a criterion):

- Criterion 3 is guarded only through cycle detection: it holds because `profile` and `content.category` depend on `course`. The wider statement "`course` depends only on `shared`" (plan Shape 4, AD-049) is true today by its imports, but from reading the two architecture tests I see no rule that would reject a new, acyclic dependency of `course` on another module's root. I did not run a mutation for that case.
- No committed HTTP test sends an unknown `courseId` to `PATCH /api/v1/me`; criterion 4 is covered at the service level (as before this change), and the probe above confirms the HTTP answer.
