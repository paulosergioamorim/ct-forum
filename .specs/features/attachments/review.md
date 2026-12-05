# Review: attachments

Reviewed: `b3024ef..bcb6d01` plus the uncommitted change (only the `**Review:**` line of `plan.md`).

## Verdict

**Needs one fix pass.** The request and the 25 criteria are implemented, and in the normal flows they behave as the
spec says. One real defect leaves objects in storage that nothing will ever delete (finding 1, reproduced). One
concurrency test does not protect the rule it is named after (finding 2). The rest is documentation (findings 3-5).

## Findings

### 1. Medium: an upload that outlasts its url leaves an object with no row, forever

Spec: criterion 14, "an upload to the same url after the rejection leaves no object once the cleanup ran"; S4,
"Nothing stays in storage without a reason"; criterion 25.

The url's 5 minutes bound only the start of a `PUT` (spike, item 4, and "O prazo da URL não limita a duração do
envio"). The cleanup deletes the object and then the row once `upload_expires_at` has passed
(`AttachmentRepository.findDue` and `claim`, `AttachmentCleanup.run`). A `PUT` started before expiry and finished
after that run creates the object afterwards. The cleanup only walks rows and never lists the bucket, so nothing
finds it again. The spike's consequence 2 ("a limpeza de órfãos cobre o resto") does not hold for this case.

Reproduced on the throwaway stack, with no change to its database:

1. As `admin`, asked for a 2000000 byte PNG, sent junk, confirmed: 422 `attachment_content_mismatch` (row
   `DISCARDED`, object deleted).
2. At once opened a second `PUT` to the same url and sent the body slowly for 323 s.
3. After the url expired, restarted the API (the cleanup runs at startup): the row was gone.
4. Finished the `PUT`: **200**. `head-object`: `ContentLength 2000000`. `SELECT count(*) FROM attachment WHERE
   storage_key = ...`: **0**.

Effect: the owner's quota is freed with the row while the bytes stay (up to 100 MiB per url, repeatable at the upload
rate, for a student too), and the file is invisible to the retention rules and to the coming LGPD erasure. It takes a
deliberately slow client, or a very slow connection together with a rejection. A first attempt that sent only about
1 byte per second was refused by RustFS with 400; a few KB per second was accepted. I used the confirm rejection; I
did not try the other ways a row can be deleted while a `PUT` is still running.

No test covers it: `AttachmentCombinedServiceTest`, criterion 14, finishes the second `PUT` before the cleanup runs.
A fix has to look at the storage (a periodic sweep of keys with no row, or a bucket expiry arrangement) or keep the
row well past expiry; the latter only narrows the window.

### 2. Low to medium: the cleanup-versus-link race test passes with the guard removed

`AttachmentLifecycleServiceTest`, "criterion 25 - a file linked while the cleanup runs is either on the post or
gone". The guard that makes this true is the condition of `AttachmentRepository.claim` (AD-052: "0 when a
confirmation or a post got there first").

In a copy of `packages/` in the session scratchpad I replaced `a.purgeAt <= :now AND a.uploadExpiresAt <= :now` in
`claim` with `a.createdAt <= :now`, so the cleanup would claim and delete a file a post had just taken. The whole
`AttachmentLifecycleServiceTest` **passed 3 of 3 runs**. Printing the outcome inside the test showed why: the link
**never won** (`LINKWON=false` in 3 of 3 runs with that mutation in place), so only the "cleanup wins" branch is ever
asserted. Publishing inserts the post before it touches the attachment, and the cleanup gets there first. No other
test covers cleanup against confirm or link in the order that needs the guard. The production code is correct; the
test would not notice if it stopped being so. A deterministic version would link or confirm between `findDue` and
`claim`.

### 3. Low: ROADMAP does not reflect the request's order and has stale lines

- Request message 1 puts attachments before LGPD. `ROADMAP.md:58-59` still lists LGPD first and attachments after it.
  (The feature itself was built first, and the plan calls LGPD "next".)
- `ROADMAP.md:86` still says RustFS compatibility "ainda não verificada; confirmar antes do plano de anexos", which
  the spike settled.
- `ROADMAP.md:13` still says "Posts só de texto".

### 4. Low: README does not tell how to point the API at the storage

`README.md` gained `STORAGE_PORT`, but the "Configuração da API" table (from line 80) lists no `STORAGE_*` variable,
and the "Trocar portas" example (from line 69) does not set `STORAGE_ENDPOINT`. Someone who changes `STORAGE_PORT`
by the README gets an API that signs urls for port 9000. `packages/api/CLAUDE.md` does list the variables.

### 5. Low: the script the plan says to run before production is not in the repository

`plan.md:183`: "Production S3 ... run the spike script there first". `spike-rustfs.md` says the code was throwaway and
kept outside the repository, and `git ls-files` has no such script. Either keep the script or reword that row.

## Request, sentence by sentence

| Request | Built | Result |
| --- | --- | --- |
| 1. attachments before LGPD | this feature, LGPD out of scope | done; ROADMAP order unchanged (finding 3) |
| 2. presigned url so the front sends straight to S3, without loading the API, with a timeout | presigned `PUT`, 5 min, bytes never pass the API; the API reads only size and 16 bytes at confirm | done; the timeout bounds the start only, which finding 1 exploits |
| 3. run the spike | `spike-rustfs.md` | done; script not kept (finding 5). I did not re-run its multipart or `POST` policy checks |
| 4. comments are plain text | no attachments on comments; plan records the user's "Só sem anexos" | done. `attachmentIds` sent to a comment is ignored (201) |
| 4. videos now too | `video/mp4`, `video/webm`, 100 MiB, 1 per post | done |
| 4. "ok": removed content's files inaccessible but retained for a while | `RETAINED` for 90 days, only the moderation route lists them | done. A url already issued to a reader keeps working for up to 5 min |
| 4. no per-user quota / 5. add a per-user quota | 524288000 bytes for students, staff exempt | done (message 5 supersedes) |
| Roadmap: RustFS in compose and tests, SDK v2 with `endpointOverride` and path-style, no Markdown images, decide upload path | as asked | done |

## Tests per rule

`./gradlew build --rerun-tasks`: successful, 553 tests, 0 failures, 0 errors, 0 skipped, ktlint included. "Would fail"
is my reading of the test unless a mutation run is named.

| Criterion | Would its test fail if the rule were wrong? |
| --- | --- |
| 1 | yes: headers, expiry, `X-Amz-Expires=300`, 403 for another size or type, 412 on a second upload |
| 2, 3, 4 | yes |
| 5 | yes: reversed order checked on create and on read, empty body |
| 6 | yes: each unusable kind, including a repeated id; concurrent creation with a slowing trigger |
| 7 | yes: signed download compared byte for byte, unsigned 403 |
| 8 | yes for the observable rule. It would not notice the `isVisible` check alone being removed, because the files have also left `LINKED` |
| 9 | yes for a per-attachment statement on read. Nothing new for "feed and search unchanged"; I checked that by diff and by the live feed's keys |
| 10 | no automated test (compose). Checked live, see below |
| 11, 12, 13 | yes: accepted list, both boundaries per type, size 0, each bad name |
| 14 | yes for both mismatches and for the late upload that ends before the cleanup; not for finding 1 |
| 15 | yes, on create and on edit, including swapping all five |
| 16 | yes: real response headers for PDF, image and video, and a unit test over all types |
| 17 | yes: 20, 21st limited, 29 s and 30 s, staff exempt, production values |
| 18 | yes: last byte, every status counts, staff exempt, reuse after cleanup. Concurrency: fails with `lockOwner` removed (mutation run) |
| 19, 20 | yes. "Two edits at once" fails with the post row lock removed (mutation run) |
| 21 | yes |
| 22 | yes: 89 days and 90 days + 1 s; the report path asserts exactly 90 days |
| 23 | yes: linked, retained, taken off, 404, roles |
| 24 | yes: 23 h, 24 h + 1 s, linked kept, counted from confirmation |
| 25 | hourly schedule, expiry bound and storage failure: yes. The race with a link: **no** (finding 2) |
| AD-052 (2), removal or deletion meeting an edit | yes: fails with `findForUpdate` replaced by `find` (mutation run) |

## Running app

There is no front end and the plan cites no capture (`captures/` does not exist), so there is no screen to compare.

I ran the API against the throwaway compose project `ctf-review` (ports 15432, 18180, 18025, 11025, 19000; API on
18080). Data was created only there (a category, posts, uploads, a ban and unban of `student`), nothing was stubbed,
and the API was restarted to make the cleanup run. The project and its volumes were removed afterwards; the volume
`ct-forum_postgres-data` was not touched. Mutations ran on a scratchpad copy; no repository code changed.

Observed as specified:

- `rustfs-init` exits 0 and creates the bucket; it also exits 0 when run again, and an object survived recreating
  the `rustfs` container.
- Preflight for `PUT` with `content-type,if-none-match` from `http://localhost:5173`: 200; from another origin: 403.
  The real `PUT` and `GET` answer `Access-Control-Allow-Origin`.
- Upload, confirm, create, read, edit and moderator removal end to end; unsigned `GET` 403; PDF sent as `attachment`
  with its UTF-8 name, PNG and MP4 as `inline`; a `Range` request on the signed url answers 206.
- Removed post: empty `attachments`; moderation list returns both files with working urls; the author's confirm 404.
- Banned user: 403 `user_banned` on both new routes (no test names these two; the gate is generic). No token 401,
  student on the moderation route 403.
- The upload url carries no checksum parameter that would break real S3. RustFS refused unsigned `x-amz-acl`,
  `x-amz-meta-*` and `x-amz-copy-source` headers on the `PUT` (403). It accepted unsigned `Content-Encoding` and
  `Content-Disposition`; the signed `GET` sets its own disposition.

## Notes, not defects

- Type detection reads signatures only: any ISO media file with `ftyp` at offset 4 (QuickTime, HEIC) passes as
  `video/mp4`, and any EBML file (Matroska) as `video/webm`. This meets "first bytes match".
- The `**Fix pass:**` line of `plan.md` is still the template, as expected before the fix pass.
