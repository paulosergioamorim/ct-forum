# Request (verbatim)

@ROADMAP.md continue o planejamento detalhado da próxima fase

Captures: none.

Context: ROADMAP.md Phase 2 - "Moderação e descoberta" (busca full-text Postgres, denúncias e fila de moderação, restrição de categorias por curso, janela de edição). Phase 1 (MVP) is built and reviewed (`.specs/features/phase-1-mvp/`).

## Answers

Round 1 (user picked the recommended option on all four):
- Course source: table in the API - `course` column on `user_profile`, student sets it via `PATCH /me` from a list of courses kept by the admin; no Keycloak claim.
- Course restriction blocks writing only (post, comment, vote); everyone reads and searches; MODERATOR/ADMIN ignore the restriction.
- Report resolution: `DISMISSED` or `ACTIONED` (content removed through the existing removal flow, with reason); cycle `OPEN -> RESOLVED`; ban stays a separate action.
- Edit window: author edits up to 15 min after creation (422 `edit_window_closed` after); soft-delete stays free; the window is a configurable constant.

Round 2 (user picked the recommended option on all four):
- Search: posts only (title + body, `portuguese` config), optional category filter, ordered by relevance (`ts_rank`) then id, cursor; comments out.
- Banned authors: their old posts stay visible in feed and search; search only excludes removed/deleted, like the feed.
- Reports: post or comment, ACTIVE only, one per user per target (409 `already_reported`), fixed reasons (`SPAM`, `OFFENSIVE`, `OFF_TOPIC`, `OTHER`) + optional text up to 300, cannot report own content; the queue groups by target (one item per content, with count), most reported first.
- Courses: admin CRUD (`POST/PATCH /courses`, `GET /courses` for all); a category holds a list of allowed courses (empty = open to all); a student has one course; no course in a restricted category = 403 `course_not_allowed`.

Round 3 (user picked the recommended option):
- Course is chosen by the student through `PATCH /me {courseId}`, no limit on changes; the restriction is self-declared (real verification waits for the university SSO).
