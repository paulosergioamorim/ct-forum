# Attachments

**Approved**: 2026-12-05 - user: "@.specs/features/attachments/plan.md implemente em worktrees com 2 subagents"
**Settled mid-build:** none
**Review:** sent at bcb6d01
**Fix pass:** done - the cleanup also deletes objects older than 24 h that no row names (door 5, finding 1); the cleanup-versus-link test now fails without the claim condition (finding 2); ROADMAP, README and the production S3 row of Out of scope corrected (findings 3-5)

## Problem

A post carries only text. The body refuses images and HTML (AD-039), so a student who wants to show a photo of an
exercise, a PDF or a video has to host it elsewhere and paste a link, which may die and which the forum can neither
moderate nor delete. The source gives no further evidence than the roadmap item.

When this ships, an author attaches images, PDFs and videos to a post, sends the bytes straight to the object storage,
and whoever can read the post can open them.

## Shape

This reuses the post's existing guards (course restriction, edit window, author rules, moderator removal, write gate,
rate limit) instead of giving attachments rules of their own. Limits, quota, type detection, linking and retention run in the
`content.attachment` slice, reached by unit tests and by service tests against Postgres and a RustFS container; time
rules read the injected `Clock` (AD-022).

1. `POST /api/v1/attachments` -> `security` (exists) - ban check and the new upload limit
2. `content.attachment` (door 1) - validates name, type, size and quota (one request at a time per owner), persists a `PENDING` attachment (door 2), answers a presigned `PUT` (door 3)
3. client -> object storage (door 4) - sends the bytes; the API does not see them
4. `POST /api/v1/attachments/{id}/confirm` -> `content.attachment` (door 1) - reads size and first bytes from storage, marks `READY`
5. `POST` and `PATCH` of a post -> `content.post` (exists) - asks `content.attachment` to link the ids to the post
6. `GET /api/v1/posts/{id}` -> `content.post` (exists) - asks `content.attachment` for the post's attachments with presigned `GET` urls
7. author deletion and moderator removal -> `content.post` (exists) - tells `content.attachment`, which sets when each file is purged
8. scheduled cleanup -> `content.attachment` (door 1) - deletes from storage what is due, then the row; then deletes the objects older than 24 hours that no row names (door 5)

```mermaid
sequenceDiagram
    participant U as client
    participant G as security (exists)
    participant A as content.attachment (door 1)
    participant P as content.post (exists)
    participant S as object storage (door 4)
    U->>G: 1. ask to upload
    G->>A: 2. create PENDING
    A-->>U: 2. presigned PUT
    U->>S: 3. bytes
    U->>A: 4. confirm
    A->>S: 4. size and first bytes
    U->>P: 5. post with attachmentIds
    P->>A: 5. link
    U->>P: 6. read post
    P->>A: 6. attachments with GET urls
    P->>A: 7. deleted or removed
    A->>S: 8. purge when due
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | `Post` may now carry up to 5 attachments; deleting or removing a post now also schedules its files (AD-052) |
| stored data | new table only; existing posts have no attachment and need no backfill |
| readers | `GET` of a post and the responses of create and edit gain `attachments`; feed, search, comments, notifications and the report queue do not change |
| infrastructure | compose and tests gain an object storage; the API gains storage settings and a new dependency |

```mermaid
erDiagram
    user_profile ||--o{ attachment : "owns"
    post |o--o{ attachment : "carries"
```

New: `attachment` and its link to `post`. One-way constraints: `owner_sub` never null, `post_id` null until linked, storage key unique, no foreign key to `user_profile` (door 2).

```mermaid
stateDiagram-v2
    [*] --> PENDING : upload asked
    PENDING --> READY : confirm accepts
    PENDING --> DISCARDED : confirm rejects, or 24 h unconfirmed
    READY --> LINKED : post created or edited with it
    READY --> DISCARDED : 24 h unlinked
    LINKED --> DISCARDED : taken off by an edit, or post deleted by its author
    LINKED --> RETAINED : post removed by a moderator
    RETAINED --> DISCARDED : 90 days after the removal
    DISCARDED --> [*] : cleanup deletes object and row
```

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `POST /api/v1/attachments` | `fileName`, `contentType`, `size` | `id`, `uploadUrl`, `uploadHeaders`, `expiresAt` | `201`, `400`, `401`, `403`, `422`, `429` | any logged-in user; without a token `401`, banned `403` |
| `POST /api/v1/attachments/{id}/confirm` | none | `id`, `fileName`, `contentType`, `size` | `200`, `401`, `403`, `404`, `409`, `422` | the owner; anyone else `404`, without a token `401` |
| `POST /api/v1/categories/{categoryId}/posts` | adds optional `attachmentIds` | post adds `attachments` | `201`, `400`, `401`, `403`, `404`, `422`, `429` | any logged-in user the category allows; without a token `401`, banned or course not allowed `403` |
| `PATCH /api/v1/posts/{id}` | adds optional `attachmentIds` | post adds `attachments` | `200`, `400`, `401`, `403`, `404`, `409`, `422` | the author; another user `403`, without a token `401` |
| `GET /api/v1/posts/{id}` | none | adds `attachments`: `id`, `fileName`, `contentType`, `size`, `url`, `urlExpiresAt` | `200`, `401`, `404` | any logged-in user; without a token `401` |
| `GET /api/v1/moderation/posts/{id}/attachments` | none | list as in `attachments` | `200`, `401`, `403`, `404` | MODERATOR and ADMIN; STUDENT `403`, without a token `401` |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. attachments are a slice of `content` | `br.edu.ctforum.content.attachment` (contract) and `.internal`; `content.post` calls it | a top-level module `attachment`: a post and its files change state together, so each would need the other |
| 2. table `attachment` | UUID v7 `id` (AD-018), `owner_sub uuid NOT NULL`, `post_id uuid` null, `storage_key` unique, no Hibernate association (AD-047) | a list of keys inside `post`: an upload exists before its post, and LGPD needs to list files by owner |
| 3. upload contract | presigned `PUT` signing `Content-Length`, `Content-Type` and `If-None-Match: *`; `uploadHeaders` is what the client must send | bytes through the API: a 100 MB video would hold a request thread and memory; `POST` with policy: signed by hand, since the spike found no need to depend on it |
| 4. object storage and its client | AWS SDK for Java v2 `s3`, `endpointOverride` and path-style from configuration, private bucket; RustFS `1.0.7` in compose and tests | MinIO client: ties the code to one server while production is S3 |

| 5. the bucket belongs to one database | the cleanup lists `attachments/` and deletes every object older than 24 hours that no row of `attachment` names | keeping the row longer after the url expires: only narrows the window, since an upload has no time limit once started. A bucket lifecycle rule: cannot tell a stray object from a file in use |

- Nothing else in this change is hard to reverse

## Criteria

### S1: a post with an image (P1)

An author uploads one image, publishes a post with it, and a reader opens it.

**Acceptance Criteria**

1. WHEN a user asks to upload a file with an accepted `fileName`, `contentType` and `size` THEN the system SHALL answer 201 with a presigned `PUT` url valid for 5 minutes and the headers `Content-Type` and `If-None-Match: *`
2. WHEN the owner confirms an upload whose object has the declared size and whose first bytes match the declared type THEN the system SHALL mark it `READY` and answer 200; confirming it again SHALL answer 200
3. IF the object is not in storage at confirmation THEN the system SHALL answer 409 `attachment_not_uploaded` and keep it `PENDING`
4. IF a user confirms an attachment that is absent or someone else's THEN the system SHALL answer 404 `attachment_not_found`
5. WHEN a post is created with `attachmentIds` of the author's `READY` attachments THEN the system SHALL link them and answer the post with `attachments` in the order sent
   - body empty with one attachment → 201
6. IF any id in `attachmentIds` is absent, someone else's, not `READY`, already on a post or repeated THEN the system SHALL answer 422 `attachment_not_usable` and create or change nothing
   - the same attachment sent in two concurrent creations → exactly one post gets it
7. WHEN an `ACTIVE` post is read THEN the system SHALL answer each attachment with a presigned `GET` url valid for 5 minutes, and an anonymous request to the same object without the signature SHALL be refused by the storage
8. WHILE a post is not `ACTIVE` the system SHALL answer it with an empty `attachments`
9. The system SHALL read the attachments of a post with a fixed number of statements whatever their count, and SHALL not change the statements or responses of the feed and the search
10. WHEN the compose stack starts THEN it SHALL provide the storage with the private bucket and CORS allowing `PUT` and `GET` with `Content-Type` and `If-None-Match` from `http://localhost:5173`

### S2: every accepted type, within limits (P1)

PDFs and videos work, and what breaks a limit or the user's quota is refused.

**Acceptance Criteria**

11. IF `contentType` is not `image/jpeg`, `image/png`, `image/webp`, `image/gif`, `application/pdf`, `video/mp4` or `video/webm` THEN the system SHALL answer 422 `attachment_type_not_allowed`
12. IF `size` is above 10485760 for an image or a PDF, or above 104857600 for a video THEN the system SHALL answer 422 `attachment_too_large`
    - 10485760 PNG → 201; 10485761 PNG → 422; 104857600 MP4 → 201; 104857601 MP4 → 422; size 0 → 400 `validation_failed`
13. IF `fileName` is empty after trim, longer than 255 characters, or holds `/`, `\` or a control character THEN the system SHALL answer 400 `validation_failed`
14. IF at confirmation the first bytes do not match the declared type, or the stored size differs THEN the system SHALL answer 422 `attachment_content_mismatch`, discard the attachment and delete the object
    - an HTML file declared `image/png` → 422; an upload to the same url after the rejection leaves no object once the cleanup ran
15. IF a post would hold more than 5 attachments or more than 1 video THEN the system SHALL answer 422 `attachment_limit_exceeded` and create or change nothing
    - 5 images → 201; 6 → 422; 1 video and 4 images → 201; 2 videos → 422
16. WHEN a PDF is opened by its url THEN the storage SHALL send it as `Content-Disposition: attachment` with the file name, and images and videos as `inline`
17. IF a STUDENT asks for an upload beyond 20 in a burst, refilled one every 30 seconds, THEN the system SHALL answer 429 `rate_limited` with `Retry-After`; MODERATOR and ADMIN are not limited (AD-033)
18. IF a STUDENT asks for an upload that would take the bytes they hold above 524288000 THEN the system SHALL answer 422 `attachment_quota_exceeded` and create nothing; MODERATOR and ADMIN have no quota
    - what counts is the declared size of every attachment of theirs not yet deleted by the cleanup: pending, ready, linked, retained or discarded
    - holding 524288000 minus 1000: asking 1000 → 201, asking 1001 → 422; two concurrent requests that fit only one at a time → exactly one 201
    - after the cleanup deletes a file, its bytes can be used again

### S3: the author changes the attachments (P1)

Adding and removing follow the edit rules of the post.

**Acceptance Criteria**

19. WHEN the author edits with `attachmentIds` within the edit window THEN the system SHALL make it the full list of the post, discard those left out and set `editedAt`
    - `[]` removes all; omitted or `null` leaves them as they are (AD-013); only `attachmentIds` sent → 200
20. IF an edit with `attachmentIds` comes from another user, after 15 minutes, or on a post that is not `ACTIVE` THEN the system SHALL answer as an edit of the body does today (403 `not_author`, 422 `edit_window_closed`, 409 `content_removed`) and change nothing

### S4: files die with their post (P1)

Nothing stays in storage without a reason.

**Acceptance Criteria**

21. WHEN an author deletes a post THEN the system SHALL discard its attachments, and the next cleanup SHALL delete object and row
22. WHEN a moderator removes a post, directly or by resolving a report, THEN the system SHALL retain its attachments for 90 days from the removal and delete them afterwards
    - 89 days → still there; 90 days and 1 second → deleted by the next cleanup
23. WHEN a MODERATOR or ADMIN asks for the attachments of a post THEN the system SHALL answer those linked or retained, with presigned urls; IF the post does not exist THEN 404 `post_not_found`
24. IF an attachment stays unconfirmed or unlinked for 24 hours THEN the next cleanup SHALL delete its object and row
    - 23 hours → kept; linked to a post → never taken by this rule
25. The system SHALL run the cleanup every hour, and IF the storage fails to delete an object THEN the row SHALL remain and the next run SHALL try again; no row SHALL be deleted before its upload url has expired

## Out of scope

| Excluded | Why |
| --- | --- |
| Attachments on comments | user: "Comentários são texto puro", meaning no attachments there; comments keep Markdown |
| A route that shows how much of the quota is used, or a different quota per user | not asked; the refusal carries its own code |
| Video conversion, thumbnails, resizing | accepted with the list of formats: files are served as sent |
| Removing image metadata (GPS) in the API | user chose "Front limpa"; a client other than the front publishes what the file holds. Added to ROADMAP Fase 4 as a requirement of `packages/web` |
| Virus scanning, DOCX, ZIP and other formats | the restricted list was chosen |
| Multipart upload | one `PUT` covers 100 MB |
| Attachments in feed and search | user: only in the open post |
| Production S3, its bucket and CORS | deploy is Fase 4; repeat the checks of `spike-rustfs.md` there first |
| LGPD export and erasure | next roadmap item; `owner_sub` is what it will need |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| Who can open an attachment | whoever can read the post | an attachment is part of the post | n |
| Url lifetimes | 5 minutes for upload and download | proposed in the conversation; it bounds the start of an upload, not its length | n |
| Unused uploads | purged after 24 hours | long enough to write a post | n |
| Upload limit | 20 in a burst, one every 30 seconds | the quota bounds the storage; this bounds how fast uploads are asked | n |
| PDF delivery | download, not inline | a PDF opened inline runs in the storage's origin | n |
| Report of an attachment | the post is reported | no separate target | n |
| Bucket creation | done by the infrastructure, not by the API | production credentials should not create buckets | n |

**Open questions:** none - all resolved or logged above.

## Sources

- `request.md` - the user's messages
- `spike-rustfs.md` - what RustFS 1.0.7 was verified to do
- Answers on 2026-12-05 - user: "Só sem anexos", "10 MB / 100 MB, 5" (at most 1 video), "Lista restrita", "90 dias; autor apaga já", "Sim, na janela", "Front limpa", "Moderador e admin", "Só no post aberto"
- Quota, 2026-12-05, replacing "sem conta por usuário" - user: "colocar uma cota por usuário"; answers: "500 MB", "Tudo até ser apagado", "Espaço ocupado", "Isentos"
