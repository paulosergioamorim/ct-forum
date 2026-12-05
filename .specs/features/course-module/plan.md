# Course module

**Approved**: 2026-12-05 - user: "sim"
**Settled mid-build:** none
**Review:** <written when the review is sent - sent at <HEAD short hash>>
**Fix pass:** <written when the fix pass is made - done - <what it changed, or no changes needed>>

## Problem

The `profile` module holds two subjects: users (profile, nickname, ban, write gate) and courses (catalogue, admin
routes, existence check). `content.category` depends on `profile` only to ask whether a course exists, and
`ProfileServiceImpl` reads the course table through `CourseRepository`, so nothing stops either subject from reaching
the other's internals. Whoever changes courses has to work inside the user module. The request gives no further
evidence.

When this ships, courses are a module of their own, `course`, and `profile` and `content.category` reach it only through
its contract. A user of the API sees no difference.

## Shape

This reuses the existing `CourseService.requireAllExist` as the only way into the new module, instead of adding a second
contract. The rules (unique name, existence, ordering) stay in `CourseServiceImpl`, reached by the existing HTTP and
service tests, with the boundary enforced by `ModularityTest` and `ContractArchitectureTest`.

1. `GET|POST /api/v1/courses`, `PATCH /api/v1/courses/{id}` -> `course` (door 1) - lists, creates, renames; persists `course`
2. `PATCH /api/v1/me` with `courseId` -> `profile` (exists) - asks `course` through `CourseService.requireAllExist`, persists `user_profile.course_id`
3. `PUT` of a category's allowed courses -> `content.category` (exists) - asks `course` through the same call, persists `category_course`
4. `course` (door 1) - depends on `shared` (exists) only

```mermaid
flowchart LR
    H[HTTP /courses] -->|1| C["course (door 1)"]
    P["profile (exists)"] -->|2 requireAllExist| C
    K["content.category (exists)"] -->|3 requireAllExist| C
    C -->|4| S["shared (exists)"]
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | nothing changes meaning; `CourseService` moves from `profile` to `course` - imported today by `content.category`, which changes its import |
| stored data | nothing to migrate: tables `course`, `user_profile.course_id` and `category_course` stay as they are |
| readers | none new; `ProfileServiceImpl` stops reading `CourseRepository` and calls the contract |

```mermaid
erDiagram
    course ||--o{ user_profile : "is chosen by"
    course ||--o{ category_course : "restricts through"
```

New: nothing - code moves only. One-way constraints: none.

## Surface

None - nothing consumed outside changes: same routes, bodies, statuses, error codes, tags and schema names.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. courses become a top-level module (AD-049, supersedes the location part of AD-024) | `br.edu.ctforum.course.CourseService`; `Course`, `CourseRepository`, `CourseServiceImpl`, `CourseController`, `CourseDto`, `courseNotFound()` in `br.edu.ctforum.course.internal`; tests in `br.edu.ctforum.integration.course` | a slice `profile.course`: it stays inside the `profile` module, which the request asks to separate it from |

- Nothing else in this change is hard to reverse

## Criteria

### S1: courses live in their own module and behave as before (P1)

The code moves, `profile` and `content.category` use the contract, and no behaviour changes.

**Acceptance Criteria**

1. The system SHALL hold the course entity, repository, service implementation, controller, response type and `courseNotFound()` in `br.edu.ctforum.course.internal`, and `CourseService` in `br.edu.ctforum.course`
2. The system SHALL keep no course class in `br.edu.ctforum.profile`, and `profile` SHALL reach courses only through `br.edu.ctforum.course.CourseService`
3. The system SHALL pass `ModularityTest` and `ContractArchitectureTest` with no new exception in either, and with `course` depending on neither `profile` nor `content`
4. IF `PATCH /api/v1/me` carries an unknown `courseId` THEN the system SHALL answer 404 `course_not_found` and change nothing
   - unknown `courseId` sent with a valid `nickname` → 404, nickname unchanged
5. The system SHALL answer `GET`, `POST` and `PATCH` of `/api/v1/courses` with the same bodies, statuses and error codes as before, the existing course tests passing with only package and import changes
6. IF a banned user calls `POST` or `PATCH` on `/api/v1/courses` THEN the system SHALL answer 403 `user_banned`
7. The system SHALL keep the committed `openapi.json` equal in content to today's, apart from the order of its entries if the package move changes it

## Out of scope

| Excluded | Why |
| --- | --- |
| Moving `user_profile.course_id` out of `profile` | the course a user chose is forum-owned profile data (AD-006) |
| Moving `category_course` out of `content.category` | the restriction belongs to the category (AD-025) |
| Migrations, foreign keys, new routes, deleting a course | the request asks only for the separation |
| The uncommitted changes of the main checkout (`CLAUDE.md`, `.claude/settings.json`) | not part of this request; the worktree starts from commit `76f8fab` |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Module name | `course` | modules are singular English names (`profile`, `moderation`, `notification`) | y |
| What "features de Curso" covers | the course catalogue: entity, routes, service and existence check; not the two course references above | each reference is data of the module that owns it | y |

**Open questions:** none - all resolved or logged above.

## Sources

- nothing - the request names no ticket, design or capture
