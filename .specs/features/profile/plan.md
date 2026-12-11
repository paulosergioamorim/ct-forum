# Profile

**Approved**: 2026-12-11 - user: "Aprovado"
**Settled mid-build:** none
**Review:** sent at edde9e7
**Fix pass:** done - `/profile` now has its own top bar on a phone, the photo block below the course and the role chips in the colours of the capture (F1); a transparent PNG or WebP gets a white background before the JPEG is made (F3); tests added for the author link in the post card, the comment and the notification (criterion 31, F4), for the upload tokens of `POST /me/avatar` (criterion 20, F5), for erasure clearing about and bio (criterion 10, F6) and for the photo in the shell (criterion 32, F7). Kept as built: one invitation line when about or bio is empty (F2), the avatar link of an author line stays `aria-hidden` next to the nickname link (F8), `@Size` counts UTF-16 units against the table's code points and the 5-minute photo url (F9)

## Problem

A user's identity in the forum is a nickname and a course that only the user sees: `GET /me` has `id`, `nickname`, `roles`,
`banned` and `courseId`, there is no way to read another user's profile, and `/profile` in the web client is a placeholder that
prints the nickname and the roles. Nobody can say anything about themselves, put a face to a name, or look at who wrote a post;
the author of every post, comment and notification is a bare nickname. Evidence: `ROADMAP.md` (Fase 4, "editar perfil
(`PATCH /me`)") and the user's request, which adds a photo, a `bio` in Markdown and an `about`; the source gives no cost.

When this ships, a user edits nickname, course, photo, `about` and `bio` on `/profile`; every author in the feed, posts,
comments, search and notifications shows their photo (or initials) and links to a public profile page that shows what that user
filled in.

## Shape

This reuses the attachment storage (presigned upload, size and type checks, purge by `purge_at`), the Markdown parser of AD-039/AD-042
(moved to `shared`, AD-095) for `bio`, the write gate, the rate limit and the account export/erasure of AD-058 instead of writing new ones. Every rule that
changes an outcome (field bounds, Markdown refusal, which photo a user has, who is a visible profile) runs in `profile`,
`attachment` and `content` services, reached by unit tests and by service tests against Postgres and RustFS.

1. `GET /api/v1/users/{id}` -> `profile` (exists) - reads the profile; 404 `user_not_found` for an unknown id or the pseudonym of a deleted account; asks `attachment` (door 1) for the photo url
2. `PATCH /api/v1/me` -> `profile` (exists) - validates `about` and `bio` (`content.Markdown` rules, no HTML, no image), persists them (door 2)
3. `POST /api/v1/me/avatar` -> `security` (exists) - ban check and the upload limit; then `attachment` (door 1) validates type and size, persists a `PENDING` row with `purpose AVATAR` (door 3), answers a presigned `PUT`
4. client -> object storage - sends the bytes
5. `POST /api/v1/me/avatar/confirm` -> `attachment` (door 1) - reads size and first bytes, makes the row the user's avatar and schedules the previous one for purge in the same transaction; `DELETE /api/v1/me/avatar` does the same without a replacement
6. any read of an author -> `content.post`, `content.comment`, `notification` (exists) - ask `content.Authors` (AD-097), which asks `attachment` for the avatar urls of the page's author subs in one statement, and fill `AuthorResponse.avatarUrl` (door 4)
7. `account` (exists) - the export gains `about`, `bio` and the avatar file; erasing the account discards the avatar and clears both texts (door 2, AD-058)
8. web: `/users/:id` (new screen), `/profile` (exists, placeholder), `AppShell` and every author line (exists)

```mermaid
sequenceDiagram
    participant W as web
    participant G as security (exists)
    participant P as profile (exists)
    participant A as attachment (door 1)
    participant C as content, notification (exists)
    participant S as object storage
    W->>P: 1. GET /users/{id}
    P->>A: 1. avatar url
    W->>P: 2. PATCH /me about, bio
    W->>G: 3. POST /me/avatar
    G->>A: 3. PENDING row, purpose AVATAR, presigned PUT
    W->>S: 4. bytes
    W->>A: 5. confirm or DELETE
    W->>C: 6. read posts, comments, notifications
    C->>A: 6. avatar urls into AuthorResponse.avatarUrl
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `attachment` stops being a slice of `content` and becomes a module of its own: `content`, `profile` and `account` depend on it, it depends on `shared` only (door 1). An `attachment` row may belong to a user (`purpose AVATAR`) and not to a post. `AuthorResponse` meant "id and nickname", now also the photo (door 4); `content.post`, `content.comment` and `notification` build it |
| stored data | `user_profile` gains two nullable columns, no backfill (existing users have no about or bio); `attachment` gains `purpose`, existing rows are `POST` (door 3) |
| readers | feed, post, comments, search, notifications (all through `AuthorResponse`), `GET /me`, the account export; moderation queue shows no author photo (it does not return `AuthorResponse`; checked in `ReportCaseResponse` at build, else it gains the same field) |

```mermaid
erDiagram
    user_profile ||--o{ attachment : "owns, one avatar"
    user_profile }o--o| course : "studies"
    post |o--o{ attachment : "carries"
```

New: `user_profile.about`, `user_profile.bio`, `attachment.purpose`. One-way constraints: at most one in-use avatar per `owner_sub`
(door 3); `about` at most 160 characters without line break and `bio` at most 5000 characters, as named `CHECK`s (door 2).

```mermaid
stateDiagram-v2
    [*] --> PENDING : avatar upload asked
    PENDING --> LINKED : confirm accepts (becomes the avatar)
    PENDING --> DISCARDED : confirm rejects, or 24 h unconfirmed
    LINKED --> DISCARDED : replaced, removed, or account erased
```

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /api/v1/users/{id}` | path `id` (uuid) | `id`, `nickname`, `courseId`, `about`, `bio`, `avatarUrl`, `createdAt` | 200, 404 `user_not_found`, 401 `unauthenticated` | any signed-in user; a stranger gets 401 |
| `GET /api/v1/me` | - | the fields it has today plus `about`, `bio`, `avatarUrl` | 200, 401 `unauthenticated` | any signed-in user; a stranger gets 401 |
| `PATCH /api/v1/me` | `nickname`, `courseId`, `about`, `bio` (all optional, at least one) | as `GET /me` | 200, 400 `validation_failed` / `html_not_allowed` / `image_not_allowed`, 403 `user_banned`, 404 `course_not_found`, 409 `nickname_taken` | the owner; 401; a banned user 403 |
| `POST /api/v1/me/avatar` | `contentType`, `size` | `uploadUrl`, `uploadHeaders`, `expiresAt` (as `POST /attachments`) | 201, 400 `validation_failed`, 403 `user_banned`, 422 `attachment_type_not_allowed` / `attachment_too_large`, 429 | the owner; 401; a banned user 403 |
| `POST /api/v1/me/avatar/confirm` | - | `avatarUrl` | 200, 403 `user_banned`, 404 `attachment_not_found` (no pending upload), 409 `attachment_not_uploaded`, 422 `attachment_content_mismatch` | the owner; 401; a banned user 403 |
| `DELETE /api/v1/me/avatar` | - | - | 204 (also when there is none), 403 `user_banned` | the owner; 401; a banned user 403 |

`AuthorResponse`, which the routes of posts, comments, search and notifications already carry, gains `avatarUrl` (door 4); it changes no status or caller.

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. `attachment` is a module independent of `content` | package `br.edu.ctforum.attachment` (root: `AttachmentService`, `AttachmentDto`, `AttachmentExportDto`, the avatar contract; `internal` for the rest); `ModuleMetadata` `allowedDependencies = ["shared"]`; `content`, `profile`, `account` list `attachment` | keeping `content.attachment` and a contract in `shared`: `profile` could still not read the photo of a user without a cycle (user's answer: "attachment vira um módulo independente de content") |
| 2. text of the profile | `user_profile.about varchar(160) NULL`, `user_profile.bio text NULL`, `CONSTRAINT user_profile_about_check CHECK (char_length(about) <= 160 AND about !~ E'[\\r\\n]')`, `CONSTRAINT user_profile_bio_check CHECK (char_length(bio) <= 5000)`; empty is stored as `NULL` | `NOT NULL DEFAULT ''`: rewrites a populated table and two spellings of empty |
| 3. an avatar is an `attachment` row | `purpose text NOT NULL DEFAULT 'POST'` with `CONSTRAINT attachment_purpose_check CHECK (purpose IN ('POST', 'AVATAR'))`; an avatar has `post_id` null; in use = `status LINKED`; `CREATE UNIQUE INDEX attachment_avatar_owner_idx ON attachment (owner_sub) WHERE purpose = 'AVATAR' AND status = 'LINKED'`; the cleanup of "unlinked after 24 h" and the quota of AD-051 skip `AVATAR` in use | a column `user_profile.avatar_id`: a second source of truth that `attachment` and `profile` must keep equal across a module boundary |
| 4. the author carries the photo | `AuthorResponse(id: UUID, nickname: String, @field:JsonInclude(NON_NULL) avatarUrl: String?)`, a presigned `GET` valid 5 minutes, computed for a whole page in one statement | `GET /users/{id}/avatar` answering 302: every `/api/v1` route needs a token and an `<img>` sends none; a public route would expose the photos to strangers |

- Doors 1 and 4 reach past this feature: each becomes an `AD-NNN` in `.specs/STATE.md` when built. The decision that moderators cannot remove or report a profile is accepted as a risk in its own `AD-NNN`, and goes to `Adiado` in `ROADMAP.md`.

## Criteria

### S1: A user writes `about` and `bio` and reads them back (P1)

`GET/PATCH /me` carry `about` and `bio`; the account export and erasure know them. No screen yet.

**Acceptance Criteria**

1. WHEN a user sends `PATCH /me` with `about` THEN the system SHALL answer 200 with the trimmed `about`, and `GET /me` SHALL return it
   - `"  Estudo Física  "` → `"Estudo Física"`; 160 characters → accepted
2. IF `about` has more than 160 characters or a line break THEN the system SHALL answer 400 `validation_failed`
   - 161 characters → 400; `"a\nb"` → 400; 160 characters → 200
3. WHEN a user sends `PATCH /me` with `bio` THEN the system SHALL store the Markdown source as sent and answer 200 with it
   - 5000 characters → 200; a table and an automatic link → 200
4. IF `bio` has more than 5000 characters THEN the system SHALL answer 400 `validation_failed`; IF it has HTML outside code THEN 400 `html_not_allowed`; IF it has a Markdown image THEN 400 `image_not_allowed`
   - 5001 characters → 400; `<b>x</b>` → 400 `html_not_allowed`; a Markdown image → 400 `image_not_allowed`; `` `<b>` `` in code → 200
5. WHEN `bio` has `@nickname` of an existing user THEN the system SHALL notify nobody (the profile is not scanned for mentions)
6. WHEN `about` or `bio` is an empty string (or only blanks) THEN the system SHALL clear it (stored `NULL`, answered as `null`); WHEN it is omitted or `null` THEN it SHALL be left as it is (AD-013)
7. IF `PATCH /me` carries none of `nickname`, `courseId`, `about`, `bio` THEN the system SHALL answer 400 `validation_failed`
8. WHEN a signed-in user asks `GET /users/{id}` for an existing user THEN the system SHALL answer 200 with `id`, `nickname`, `courseId`, `about`, `bio`, `avatarUrl` and `createdAt`, whether the user is banned or not and with no mark of a ban
   - a banned user → 200 with the same fields
9. IF `{id}` is not a user or is the pseudonym of a deleted account THEN the system SHALL answer 404 `user_not_found`
10. WHEN a user's data is exported THEN the export SHALL include `about` and `bio`; WHEN the account is erased THEN both SHALL be cleared (AD-058)

### S2: Files live in a module of their own (P1)

No visible change: attachments of posts behave as before. It is what lets `profile` and the photo reach each other (door 1).

**Acceptance Criteria**

11. The system SHALL keep every behaviour of attachments of posts (plan attachments criteria 1-23) with the same routes, codes and `openapi.json`, from the module `attachment`
    - the existing attachment, post-attachment and account tests pass with only their package names changed
12. The system SHALL have `attachment` depend on `shared` only, and `content`, `profile` and `account` depend on `attachment`; `ModularityTest` and `ContractArchitectureTest` SHALL fail on any other dependency

### S3: A user sets, replaces and removes their photo (P1)

**Acceptance Criteria**

13. WHEN a user asks `POST /me/avatar` with `image/jpeg`, `image/png` or `image/webp` of up to 2 MB THEN the system SHALL answer 201 with a presigned `PUT` valid for 5 minutes, and persist a `PENDING` row of `purpose AVATAR`
14. IF the type is not one of the three THEN the system SHALL answer 422 `attachment_type_not_allowed`; IF `size` is over 2 MiB (2097152) THEN 422 `attachment_too_large`
    - `image/gif` → 422; `application/pdf` → 422; 2097152 → 201; 2097153 → 422
15. WHEN the user confirms and the object is there, with a size and first bytes that match THEN the system SHALL make the row `LINKED` (the user's avatar), answer 200 with `avatarUrl`, and in the same transaction discard the previous avatar, if any, setting its `purge_at`
16. IF no upload is pending THEN the system SHALL answer 404 `attachment_not_found`; IF the object is missing THEN 409 `attachment_not_uploaded` (as for the files of a post); IF the first bytes are not of the declared type THEN 422 `attachment_content_mismatch` and the row SHALL be `DISCARDED`
17. WHEN a user asks `DELETE /me/avatar` THEN the system SHALL discard the avatar and answer 204; IF there is none THEN 204 as well
18. WHEN two confirmations of the same user run at once THEN exactly one avatar SHALL remain in use (door 3, `attachment_avatar_owner_idx`)
19. WHEN a banned user calls any of the three routes THEN the system SHALL answer 403 `user_banned`
20. WHEN a user asks `POST /me/avatar` more often than the upload limit of `POST /attachments` allows THEN the system SHALL answer 429 `rate_limited` with `Retry-After`, sharing the same upload tokens
21. WHEN a user's data is exported THEN the export SHALL list the avatar with a download url valid for 5 minutes; WHEN the account is erased THEN the avatar SHALL be discarded and its object deleted by the cleanup
22. WHILE an avatar is in use, the cleanup SHALL NOT discard it for being unlinked, and its size SHALL NOT count against the attachment quota of the user
    - a `LINKED` avatar with `post_id` null, older than 24 h → kept

### S4: Every author shows a photo (P1)

**Acceptance Criteria**

23. WHEN a post, a comment, a feed or search page, or a notification is read THEN every `author` / `actor` SHALL carry `avatarUrl` when that user has an avatar, valid for 5 minutes, and none (property absent) when not
    - a page of 20 posts by 3 authors, 2 with photo → 2 distinct authors with `avatarUrl`, the third without
24. The system SHALL read the avatars of a page in one statement, whatever the number of authors (the statement-count tests of the feed, comments, search and notifications SHALL still pass with the same counts plus one)
25. IF an author is a deleted account or its content is not visible THEN the author SHALL be absent, as today, with no `avatarUrl`
26. WHEN `GET /me` or `GET /users/{id}` is read THEN `avatarUrl` SHALL be present only when the user has an avatar

### S5: A public profile screen and authors that lead to it (P1)

The screen `/users/:id` has no capture in the prototype (`captures/perfil-light.png` draws `/profile`, not this): outcomes only, held to the design system.

**Acceptance Criteria**

27. WHEN a user opens `/users/:id` of an existing user THEN the system SHALL show the photo (initials of the nickname when there is none, as in `captures/perfil-light.png`), `@nickname`, the course name when there is one, `Entrou em <mês> de <ano>` from `createdAt`, the `about` when there is one and the `bio` rendered as Markdown (the renderer of posts) when there is one
28. WHEN the user has no `about` and no `bio` THEN the screen SHALL show neither section, no empty box
29. WHEN a user opens `/users/:id` of their own id THEN the screen SHALL show "Editar" that leads to `/profile`, and, for each of `about` and `bio` that is empty, a line "Conte algo sobre você." that leads to `/profile`
30. WHILE the profile loads THE screen SHALL show the loading state of the other screens; IF the API answers 404 `user_not_found` THEN it SHALL show the not-found page; IF any other error THEN the error state with "tentar de novo" of the other screens
31. WHEN a user clicks the photo or the nickname of an author in the feed card, the post, a comment, a search result or a notification THEN the system SHALL go to `/users/:id` of that author, and a deleted or hidden author (no author) SHALL not be a link
32. WHEN the user has a photo THEN the shell's "Perfil" item of `AppShell` SHALL show it in place of the icon, and the initials when there is none; it still goes to `/profile`
33. WHERE the width is 390 px or 1280 px the screen SHALL fit without horizontal scroll; the long `bio` SHALL scroll with the page

### S6: A user edits the profile on `/profile` (P1)

`/profile` is the prototype's `Perfil`; this slice builds its "Seu perfil" card and adds photo, `about` and `bio`. "Atalhos" keeps what it is today (the moderation link, without counts, AD-079); "Seus dados" and "Excluir conta" are not drawn here (Out of scope).

**Acceptance Criteria**

34. WHEN a user opens `/profile` THEN the system SHALL show the "Seu perfil" card as in `.specs/features/profile/captures/perfil-light.png` (`.specs/features/profile/captures/perfil.dc.html`) and `perfil-dark.png`, with the new fields below the course: the photo block, "Sobre você" and "Bio (Markdown)"
35. WHEN the user chooses "Salvar alterações" with a valid form THEN the system SHALL send `PATCH /me` and show "Perfil atualizado." as in `perfil-salvo.png`
36. IF the nickname is in use THEN the screen SHALL show `Esse apelido já está em uso (nickname_taken).` as in `perfil-apelido-em-uso.png`; IF it breaks the format THEN `Use 3 a 30 letras, números ou _ (validation_failed).`
37. WHEN the user types in "Sobre você" THEN the field SHALL accept 160 characters and no line break (Enter does not break the line); WHEN in "Bio (Markdown)" THEN 5000 characters; the form SHALL validate with the generated Kubb schema (AD-081)
38. IF the server answers 400 `html_not_allowed` or `image_not_allowed` for the bio THEN the field SHALL show "A bio não aceita HTML." / "A bio não aceita imagens." (these states are not in the capture: wording is the builder's, in `formMessages`)
39. WHEN the user chooses "Trocar foto" and picks a JPEG, PNG or WebP of any size THEN the system SHALL crop the middle square, scale it to 512 px, re-encode it (dropping EXIF and GPS), upload it by the presigned `PUT`, confirm it, and show the new photo
    - a 4000x3000 JPEG with GPS → a 512x512 file with no EXIF; a 2.5 MB source that re-encodes under 2 MB → accepted
40. IF the file is not JPEG, PNG or WebP, or the re-encoded image is over 2 MB, or the upload or confirmation fails THEN the screen SHALL say so by `notify` (AD-082) and keep the current photo
41. WHEN the user has a photo and chooses "Remover foto" THEN the system SHALL send `DELETE /me/avatar` and show the initials; the button SHALL be absent when there is no photo
42. IF the server answers 403 `user_banned` or 429 to any save THEN the screen SHALL show it by `notify` and keep the form as typed
43. WHEN the saved profile changes THEN the cached `GET /me`, the shell and `/users/:id` of the user SHALL show the new data without a reload
44. WHERE the width is 390 px (the capture) or 1280 px the card SHALL fit without horizontal scroll

## Out of scope

| Excluded | Why |
| --- | --- |
| Report or moderator removal of a profile, bio or photo | user: accepted risk (round 1, answer 8); `AD-NNN` and `Adiado` |
| "Seus dados" and "Excluir conta" cards of the prototype's `Perfil` | belong to the LGPD screens plan (ROADMAP Fase 4) |
| A crop tool or preview of the `bio` | the middle square is cropped without a dialog; `bio` has no preview |
| Photo in the moderation queue | the queue does not return `AuthorResponse`; revisit if it does |
| Animated or GIF photo | not one of the three formats |
| Follow, message or list of a user's posts on the profile | not asked |
| Notifying a user about a mention in a bio | the profile is not scanned (criterion 5) |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Where "own profile" lives | `/profile` is the edit form of the prototype, `/users/:id` the public screen, "Editar" on one's own id | user: "`/profile` = edição, `/users/:id` = público (Recomendado)" | y |
| Authors link to the profile | photo and nickname, everywhere `AuthorResponse` is shown | user: "Sim, foto e apelido (Recomendado)" | y |
| `attachment` module | independent of `content` | user: "attachment vira um módulo independente de content" | y |
| `avatarUrl` in `AuthorResponse`, no `GET /users/{id}/avatar` | presigned url, 5 minutes | user: "A1" | y |
| Join date wording | `Entrou em dezembro de 2026` | nothing in the prototype; plain pt-BR | n |
| Photo re-encoded as | JPEG, quality 0.9, from a canvas (WebP encoding is not available in every browser) | the user asked for EXIF and GPS removed, not for the format | n |
| Photo is cropped | the middle square, with no crop dialog | the user said "o front recorta quadrado" without a tool | n |
| Photo upload limit | shares the tokens of `POST /attachments` (`UPLOAD`) | one limit per kind of action (AD-033) | n |
| Shell shows the photo | the "Perfil" item of `AppShell` | the shell is the only place besides the pages | n |
| Course on the public profile | `courseId` resolved to the name by the web client from the courses it already lists | the API stays a contract of ids (AD-021) | n |

**Open questions:** none - all resolved or logged above.

## Differences from the source

The prototype's `Perfil` does not draw a photo, `about`, `bio` or a public profile; these are additions, not removals of anything it draws. It departs from it by showing, on `/profile`, only the card "Seu perfil" and the existing "Atalhos" (as AD-079 left it), because "Seus dados" and "Excluir conta" are built by their own plan.

| Source shows | Product shows | Confirmed |
| --- | --- | --- |
| "Seus dados" and "Excluir conta" cards on `Perfil` | not in this feature (kept by the LGPD screens plan) | y - AD-094 |

## Sources

- Design prototype "Fórum universitário — protótipo de design", artboard `Perfil` (https://claude.ai/artifact/7sMVxja4yaLbhNLXgfbQtA, version `1796784142-e6bd`, read 2026-12-11) - binding (AD-068) - the form of `/profile`
- ![Perfil, light](captures/perfil-light.png) - binding - "Seu perfil" card, "Atalhos"
- ![Perfil, dark](captures/perfil-dark.png) - binding - dark theme
- ![Apelido em uso](captures/perfil-apelido-em-uso.png) - binding - nickname error
- ![Perfil salvo](captures/perfil-salvo.png) - binding - saved state
- `.specs/features/profile/request.md` - the request and the three rounds of answers
