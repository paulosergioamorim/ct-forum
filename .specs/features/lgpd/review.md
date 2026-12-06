# Review: lgpd

Reviewed: `958fc1f..738fc97`, plus the uncommitted `Approved` / `Review` lines of `plan.md`.

## Verdict

**Pass, with findings.** The request and criteria 1-32 are implemented, and I found no blocking defect. Two narrow
races leave a state the criteria forbid until the second erasure (F1, F2), two guards have no test that fails without
them (F3, F4), and two documents were not updated (F5, F6).

## How it was checked

- `./gradlew build --rerun-tasks` in `packages/api`: BUILD SUCCESSFUL, 104 suites, 639 tests, 0 failures, 0 skipped
  (tests, ktlint, OpenAPI check; Keycloak, Postgres and RustFS from Testcontainers).
- Read the request, plan, research, decisions, the production diff and the new and changed tests.
- `openapi.json` statuses of the four routes match `Surface`.
- Probes and two mutations ran on a copy of `packages/api` and `packages/infra` in the session scratchpad, against
  Testcontainers databases; the copy was removed afterwards. No browser stubs. The compose stack was not started.
- No screen and no captures (API only).
- Not checked: the legal citations of `research.md` against the official pages; the README's manual steps for adding
  `forum-account` to an existing dev realm.

## Findings

### F1 (low): an event still holding the old `sub`, consumed after the erasure, creates a notification for it

Criteria 22 and 12. `NotificationService.record` (`notification/internal/NotificationService.kt:48-61`) drops only
users whose profile is marked `deleted`. After the erasure the old `sub` has no profile at all, so it counts as
reachable. `PendingEvents.replaceSub` rewrites the stored JSON, not an event object a listener already holds in memory.

Probe: erase an account, then publish `PostPublished(post, other, mentions = {old sub})`. Result:
`notifications for old sub: 1`, `places naming old sub: [notification.recipient_sub, account_deletion.sub]`.

Reach: only a listener running while the erasure commits (a resubmission reads the rewritten JSON). The second erasure
deletes the row, 24 h after the identity is deleted, so later if Keycloak keeps failing. The test of criterion 22
(`AccountErasureServiceTest.kt:418`) publishes events that already name the pseudonym, so it cannot see this. A user
with no profile could be treated as unreachable too.

### F2 (low): a comment edit under way during the erasure publishes the comment again

Criterion 15. `CommentServiceImpl.edit` (`content/comment/internal/CommentServiceImpl.kt:163`) reads the comment
without a lock, and Hibernate then writes `status` and `body` back from that read.

Probe, `eraseContent: true`: edit transaction left open, job run, edit committed. Result:
`{status=ACTIVE, body=texto da edição em curso}`, and another user listing the comments sees that text. After setting
`identity_deleted_at` by hand and advancing 24 h, the job left `{status=DELETED_BY_AUTHOR, body=}`.

So the second erasure repairs it, as designed for writes under way, but until then the text is public under
`usuário removido`, and with no end while the Keycloak deletion fails. The window is milliseconds in real use. Posts are
not affected: their edit locks the row (AD-052).

### F3 (test gap): nothing fails if the second erasure forgets the pseudonym's content

`val authors = listOf(sub, pseudonym)` (`PostServiceImpl.kt:110`, `CommentServiceImpl.kt:140`) is the only thing that
repairs F2 and its post equivalents. Mutation: both changed to `listOf(sub)`; all 75 tests of
`integration.account.*` and `*Profile*` passed. The criterion 31 test writes its stragglers under the old `sub` only.

### F4 (test gap): nothing fails if a generated nickname is checked too early

Criterion 20, "never generated for a new profile". `ProfileServiceImpl.ensureProfile` (line 42) checks
`isRetired` after the insert so that it waits for an erasure still giving the nickname up. Mutation: check moved before
the insert (applied in the same run as F3); no test failed. The code as committed is correct by reading. Only the
rename path has a concurrent test (`AccountErasureServiceTest.kt:368`).

### F5 (docs): the two `CLAUDE.md` files do not know the new client

`CLAUDE.md` lists the realm clients as `forum-web`, `forum-api`, `forum-e2e`, without `forum-account`.
`packages/api/CLAUDE.md` lists the environment variables without `KEYCLOAK_ADMIN_CLIENT_ID` and
`KEYCLOAK_ADMIN_CLIENT_SECRET`, and names only `KeycloakLoginTest` as using a Keycloak container. `README.md` is up to
date.

### F6 (docs, trivial): AD-010 does not say it was amended

AD-057 says "Amends AD-010", but AD-010 still reads `active`; other amended rows read `active, amended by AD-NNN`.

## The request, sentence by sentence

| Request | Built | Result |
| --- | --- | --- |
| 1-4: what is needed, sources, official research, personal project | `research.md` | present |
| 5: save the consultation in ai-memory | page `concepts/lgpd-marco-civil-consulta.md`, found by a read-only query | done |
| T1.1, 14: keep texts, author "usuário removido", new id | pseudonym profile | done |
| T1.2, 15: option to erase texts, as deleted by the author, replies stay | `eraseContent` | done (F2) |
| T1.3, T1.4, 7, AD-053: delete files, keep removed evidence 90 days, record the decision | discard, `RETAINED` kept, AD-053 | done |
| T1.5: delete votes, keep `score` | yes | done |
| T1.6: swap the `sub`, clear free text | reports, cases, actions, pending events; details and ban reasons erased | done (F1) |
| T1.7, 13: 7 days, account works normally, only explicit cancel | yes | done |
| T1.8, 21: banned, moderator and admin may export and delete | yes | done |
| T1.9, "A": keep nothing to recognize a banned user | no e-mail hash; only the nickname hash | done |
| T1.10, 18: immediate JSON, origin, purpose, temporary links; listed contents; never who moderated or reported | export | done |
| T1.11: leave `@nickname` mentions, do not free the nickname | `retired_nickname` | done (F4) |
| T1.12: no admin deletion of others | no such route | done |
| "i": removed text follows the 90 days | S4 | done |
| 16: erase text already deleted by the author, always | yes | done |
| 17: delete notifications received and caused | yes | done (F1) |
| 19: 3 in a row, then 1 per 20 min; staff unlimited | `EXPORT` limit, HEAD counted | done |
| 20: confirm with own nickname | `nickname_mismatch` | done |
| 22: no e-mail | none sent | done |
| 11: client `forum-account` | realm file, `KeycloakUsers` | done (F5) |
| 12-13: removal reason erased with the text; reports stay open; Keycloak self-deletion disabled | AD-055; queue untouched; asserted by a test | done |
| 14-16: parallel with at most 3 agents, saved in the plan | `Execution` section, merge commits, no worktree left | done |

## Rules and their tests

"Fails if wrong" is my judgement from reading the test, except where a mutation is named.

| Criterion | Would the test fail if the rule were wrong? |
| --- | --- |
| 1 | Yes: every section compared by value, including deleted and removed text, empty account, absent claims |
| 2 | Yes: searches the JSON for the ids and nicknames of three other users, with non-empty sections |
| 3 | Yes: each of five file states, `X-Amz-Expires=300`, real download |
| 4 | Partly: fails on a missing or blank section; the wording of source and purpose is not checkable |
| 5 | Yes: exactly 9 statements for 0, 1 and 6 items of each kind |
| 6 | Yes: 3 then 429, `Retry-After`, refill at 20 min minus 1 s and at 20 min, staff, HEAD |
| 7, 8, 9 | Yes: unit, service and HTTP; concurrent double request; uncommitted erasure against cancel |
| 10, 11 | Yes: reads, writes and visibility while waiting; banned routes open, other writes refused, route coverage test |
| 12 | Yes: scans every column of the schema, with a non-vacuous list before, 7 days minus 1 s untouched |
| 13, 14, 16, 18, 19 | Yes: row values compared before and after |
| 15 | Yes for the sequential rule (search, tree, replies); not for F2 |
| 17 | Yes: states, unchanged `purge_at`, cleanup before and after the 90 days |
| 20 | Yes for refusal, letter case, rename race; **no** for generation under concurrency (F4) |
| 21 | Yes: eleven routes, one with an encoded letter, no profile created |
| 22 | Partly: covers events naming the pseudonym; not one holding the old `sub` (F1) |
| 23 | Yes: trigger makes one module fail; that account unchanged, the other erased, retry |
| 24 | Yes: both orders, with the waiting asserted |
| 25 | Yes: direct and by report, 89 days, 90 days minus and plus 1 s, older than 90 days at erasure |
| 26, 27 | Yes: later removal of kept content; accounts staying, waiting, and a leaving moderator's reasons |
| 28 | Yes: migrates a database from version 32 with existing removals |
| 29, 30 | Yes: real Keycloak (absent user, disabled client, missing role) and a fake server (redirects, foreign 404) |
| 31 | Yes for writes under the old `sub`, 24 h minus 1 s, failed last erasure; **no** for the pseudonym branch (F3) |
| 32 | Yes: same e-mail signs up in a real Keycloak, new `sub`, not banned, may write |
| Door 5, AD-056, self-deletion disabled | Yes: client flags and roles read from Keycloak; encoded paths against ban and limit |
