# LGPD: account export and deletion

**Approved**: 2026-12-05 - user: "@.specs/features/lgpd/ implemente"
**Settled mid-build:** after the review, 2026-12-05, the identity is deleted by hand (AD-062): "Sobre o forum-account, acho que seria melhor a exclusão manual a partir do painel do kc, quando requisitado, por agora, ao invés de ter uma possibilidade de vazamento de uma chave tão sensível"; on the early deletion, the log warning and how the admin learns of requests, asked and answered in `request.md` 18-22; "pode atualizar o plano e implementar em um subagente, mas já penso no futuro em implementar um sistema de emails". The review and fix pass lines below are of the build before this change
**Review:** sent at 738fc97
**Fix pass:** done - F2: editing and deleting a comment lock its row (AD-061); F3 and F4: tests for the last erasure of what landed on the pseudonym and for a new profile meeting the erasure of a nickname; F6: AD-010 marked as amended. Not changed: F1 (see the report) and F5 (`CLAUDE.md` files, left to the user)

## Problem

A user cannot get a copy of what the forum holds about them, and cannot leave. Their identity stays in Keycloak, and
their profile, content, votes, files, reports and notifications stay in the API under their `sub`, with no route to
remove any of it. The roadmap asks for export and deletion that keep the comment tree and remove personal data from
Keycloak and from the API. The project is personal for now (`research.md`).

When this ships, a user downloads their data, asks for the account to be deleted, has 7 days to change their mind, and
afterwards nothing in the forum leads back to them, except the moderation evidence kept for a limited time.

## Shape

This reuses the states of content (deleted by author, removed by moderator), the attachment cleanup, the scheduled
jobs and the write gate instead of a second way of hiding or purging things. Every rule runs in the API, reached by
unit tests and by service tests against Postgres, RustFS and, for signing up again, a Keycloak container; time rules read
the injected `Clock` (AD-022).

1. request -> `security` (exists) - refuses a deleted account (door 2), counts exports
2. `GET /api/v1/me/export` -> `account` (door 1) - asks `profile`, `content`, `moderation` and `notification` (exist) for what each holds of the caller
3. `/api/v1/me/deletion` -> `account` (door 1) - records, shows or cancels a deletion request (door 2)
4. hourly job -> `account` (door 1) - for each due request, one transaction in which each module erases or reassigns its own data (door 6), to a pseudonym (door 3)
5. admin -> `account` (door 5) - lists the erased accounts, deletes each user in the identity provider's console, confirms it
   same job - warns in the log of what awaits confirmation and, 24 hours after one, runs the erasure once more and drops the request
6. hourly job -> `content` and `moderation` (exist) - erase the text of removed content of deleted accounts, and the reason of its removal, when its 90 days end (door 4)

```mermaid
sequenceDiagram
    participant U as client
    participant G as security (exists)
    participant A as account (door 1)
    participant M as profile, content, moderation, notification (exist)
    participant D as admin
    participant K as identity provider (exists)
    U->>G: 1. any request
    U->>A: 2. export
    A->>M: 2. what is held of this sub
    U->>A: 3. ask, read or cancel deletion
    A->>M: 4. erase or reassign to the pseudonym
    D->>A: 5. list what awaits
    D->>K: 5. delete the user, by hand
    D->>A: 5. confirm
    M->>M: 6. erase removed text and reason when due
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | an author may be a deleted account: `author` keeps its shape, with a new id and nickname `usuário removido`; a nickname once held by a deleted account is never given again |
| stored data | new tables for deletion requests and retired nicknames; `user_profile` marks pseudonyms; `post` and `comment` gain the removal time, filled from `moderation_action` for what is already removed |
| readers | feed, post, comments, search, notifications and the report queue show the pseudonym wherever they showed the account; ban and unban of a pseudonym answer as for an unknown user; the write gate lets the deletion routes through for a banned user |
| notifications | none is created for or from a deleted account, also by an event still pending |
| filters | the write gate, the rate limit and the refusal of a deleted account no longer go by the path as sent, which `%xx` escaped (AD-056) |
| infrastructure | none for the identity: the API holds no credential of the identity provider and the realm gains no client (AD-062) |
| operation | someone with the `ADMIN` role has to delete each user in the Keycloak console and confirm it |

```mermaid
erDiagram
    user_profile ||--o| account_deletion : "asks"
    user_profile ||--o{ post : "writes"
    user_profile ||--o{ comment : "writes"
```

New: `account_deletion`, `retired_nickname`. One-way constraints: one request per `sub` (door 2); a pseudonym is a
`user_profile` row that no account owns (door 3).

```mermaid
stateDiagram-v2
    [*] --> REQUESTED : user asks
    REQUESTED --> [*] : user cancels
    REQUESTED --> ERASED : 7 days later, data erased in the API
    ERASED --> IDENTITY_DELETED : an admin deletes the Keycloak user and confirms
    IDENTITY_DELETED --> [*] : 24 h later, erased once more and dropped
```

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET /api/v1/me/export` | none | `generatedAt`, `identity`, `profile`, `posts`, `comments`, `votes`, `attachments`, `reports`, `notifications`, `moderationActions` | `200`, `401`, `429` | the caller, banned too; without a token `401` |
| `POST /api/v1/me/deletion` | `nickname`, `eraseContent` (optional, default `false`) | `requestedAt`, `effectiveAt`, `eraseContent` | `201`, `400`, `401`, `409`, `422` | the caller, banned too; without a token `401` |
| `GET /api/v1/me/deletion` | none | `requestedAt`, `effectiveAt`, `eraseContent` | `200`, `401`, `404` | the caller, banned too; without a token `401` |
| `DELETE /api/v1/me/deletion` | none | none | `204`, `401`, `404`, `409` | the caller, banned too; without a token `401` |
| `GET /api/v1/admin/account-deletions` | none | `items`: `sub`, `erasedAt`, `consoleUrl` | `200`, `401`, `403` | `ADMIN` |
| `POST /api/v1/admin/account-deletions/{sub}/confirmation` | none | none | `204`, `400`, `401`, `403`, `404`, `409` | `ADMIN` |
| every route under `/api/v1` | a token of a deleted account | `account_deleted` | `401` | nobody holding such a token |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. module `account` | `br.edu.ctforum.account`, allowed to use `profile`, `content`, `moderation`, `notification`, `shared`; each of those exposes in its root what it exports and how it erases; `security` may use `account` | inside `profile`: `content` already uses `profile`, so `profile` reaching `content` would be a cycle |
| 2. table `account_deletion` | `sub uuid` primary key, `pseudonym uuid`, requested, effective, erased and identity-deleted times, `erase_content boolean`; a row from `ERASED` on makes every request of that `sub` answer `401` | refusing by Keycloak alone: a token issued before the deletion stays valid until it expires, and a write would recreate the profile |
| 3. pseudonym | a random UUID per deleted account replaces the `sub` in every table; it has a `user_profile` row marked deleted with nickname `usuário removido`; nickname uniqueness applies to unmarked rows only | keeping the `sub`: it is the key that leads back to the person. `author: null`: already means content that is not visible |
| 4. removal time on content | `post` and `comment` store when a moderator removed them | reading `moderation_action` from `content`: a dependency from `content` on `moderation`, which already uses `content` |
| 5. identity provider | the API holds no credential of Keycloak and never calls it to change a user; an admin deletes the user in the console and confirms it to the API, which records the identity-deleted time of door 2 (AD-062) | a client `forum-account` with `realm-management/manage-users`, built first: whoever got its secret could also set the password of any user, an admin included. Dropping the request without a confirmation: the person could sign in again and get a new profile |
| 6. erasure is one transaction | `account` calls each module synchronously; all of it happens or none | events per module (AD-035): the account would be half erased between listeners, and the events would carry the `sub` being erased |
| 7. retired nicknames | table holding the SHA-256 of the lowercase nickname, linked to nothing | keeping the nickname on the pseudonym row: it would name the person on every kept post |

- Nothing else in this change is hard to reverse

## Criteria

### S1: a user downloads their data (P1)

One request answers everything the forum holds about the caller.

**Acceptance Criteria**

1. WHEN a user asks for the export THEN the system SHALL answer 200 with, for the caller only: `identity` (name, e-mail and username present in the token), `profile` (nickname, creation, course, ban date), every post and comment with title, body, state and dates, every vote, every attachment (name, type, size, state), every report they made (target, reason, details, date), every notification they received (type, source, date, read), and every ban, unban or removal they suffered (action, date, reason)
   - deleted and removed posts and comments are included with their text; a user who never wrote → 200 with empty lists
2. The system SHALL NOT put in the export the id or nickname of any other user, including who moderated, who reported the caller and who caused a notification
3. WHEN the export lists an attachment that is on a post, ready or retained THEN the system SHALL give it a download url valid for 5 minutes, and none otherwise
4. The system SHALL state in the export, for each section, where the data came from and what it is used for
5. The system SHALL read the export with a fixed number of statements whatever the number of items
6. IF a STUDENT asks for more than 3 exports in a burst, refilled one every 20 minutes, THEN the system SHALL answer 429 `rate_limited` with `Retry-After`; MODERATOR and ADMIN are not limited

### S2: a user asks to leave, and may change their mind (P1)

The request is recorded for 7 days and can be cancelled.

**Acceptance Criteria**

7. WHEN a user sends their current nickname to `POST /api/v1/me/deletion` THEN the system SHALL answer 201 with `effectiveAt` 7 days after `requestedAt`
   - the nickname in other letter case → 201; `eraseContent` omitted → `false`; MODERATOR and ADMIN → 201
8. IF the nickname is not the caller's THEN the system SHALL answer 422 `nickname_mismatch`; IF a request already exists THEN 409 `deletion_already_requested`
9. WHEN the caller reads or cancels the request THEN the system SHALL answer 200 with it, or 204; with none, 404 `deletion_not_requested`
10. WHILE a request is not due the system SHALL treat the account as before: reads, writes and visibility of its content are unchanged, and signing in does not cancel it
11. WHILE a user is banned the system SHALL accept their export and their deletion routes, and keep refusing their other writes with `user_banned`

### S3: the account is erased in the API (P1)

After 7 days nothing in the forum leads back to the person.

**Acceptance Criteria**

12. WHEN the hourly job finds a request past `effectiveAt` THEN the system SHALL erase the account, and afterwards the old `sub` SHALL appear in no table but `account_deletion`
    - checked over every column of the schema, pending events included; 7 days minus 1 second → untouched
13. WHEN an account is erased THEN every post, comment, attachment, report and moderation record that named it SHALL name one new pseudonym, whose author shows as nickname `usuário removido`; two erased accounts get different pseudonyms
14. WHEN an account is erased with `eraseContent` false THEN its active posts and comments SHALL stay as they were, but for the author
15. WHEN an account is erased with `eraseContent` true THEN its active posts and comments SHALL become deleted by the author, with title and body erased, and the replies of others SHALL stay in the tree
    - the erased words are found by no search
16. WHEN an account is erased THEN the title and body of what its author had already deleted SHALL be erased, whatever `eraseContent`
17. WHEN an account is erased THEN its pending, ready and linked attachments SHALL be discarded and its retained ones SHALL stay until 90 days after the removal (AD-053)
18. WHEN an account is erased THEN its votes SHALL be deleted with every `score` unchanged, and the notifications it received or caused SHALL be deleted
19. WHEN an account is erased THEN the details of the reports it made and the reason of every ban and unban of it SHALL be erased; the cases and actions stay
20. WHEN an account is erased THEN its profile, ban and course SHALL be gone, and its nickname SHALL be refused to anyone with 409 `nickname_taken`, in any letter case, and never generated for a new profile
21. IF a request arrives with the token of an erased account THEN the system SHALL answer 401 `account_deleted` and create nothing
22. IF an event from before the erasure is consumed after it THEN the system SHALL create no notification for or from the pseudonym
23. IF erasing fails in any module THEN the system SHALL change nothing of that account, erase the other due accounts, and try again at the next run
24. IF a cancellation meets the job on the same request THEN exactly one SHALL win: the request is cancelled and nothing erased, or the account is erased and the cancellation answers 409 `deletion_in_progress`

### S4: removed text ends with its evidence period (P1)

What a moderator removed stays 90 days and then goes, for deleted accounts.

**Acceptance Criteria**

25. WHEN an account is erased THEN the text of its content removed by a moderator, and the reason written for the removal, SHALL stay until 90 days after the removal and be erased by the first run after that, whatever `eraseContent` (AD-054, AD-055)
    - removed directly or by resolving a report; removed 89 days ago → text and reason stay; 90 days and 1 second → both erased; removed more than 90 days before the erasure → erased in the same run
26. WHEN a moderator removes content of an erased account that had been kept THEN its text and the reason of that removal SHALL be erased 90 days after it
27. The system SHALL NOT erase by this rule any content or removal reason of an account that was not deleted
28. WHEN the system migrates THEN content already removed SHALL take its removal time from the moderation record

### S5: the identity is gone too (P1)

An admin removes the identity by hand, and the person cannot sign in again with the deleted account.

**Acceptance Criteria**

29. WHEN an ADMIN asks for the pending identity deletions THEN the system SHALL answer 200 with, for each account erased in the API whose identity deletion is not confirmed, its `sub`, `erasedAt` and the address of that user in the Keycloak console, longest waiting first
    - a request still in its 7 days, due but not yet erased, or already confirmed is not listed
30. WHEN an ADMIN confirms the identity deletion of an erased account THEN the system SHALL answer 204 and record the time, and a repeated confirmation SHALL answer 204 without changing it
    - IF the `sub` has no request THEN 404 `deletion_not_requested`; IF the account is not yet erased THEN 409 `deletion_not_erased` and nothing changes; MODERATOR and STUDENT → 403 `forbidden`
31. WHEN 24 hours have passed since the confirmation THEN the system SHALL erase once more under the same pseudonym and drop the request, so that no table holds the old `sub`
32. WHEN someone signs up again with the e-mail of a deleted account THEN the system SHALL treat them as a new user, without its ban (AD-054)
33. WHILE the identity deletion of an erased account is not confirmed the system SHALL keep the request and keep refusing its token, however long
34. WHEN the hourly job finds erased accounts awaiting confirmation THEN the system SHALL log one warning with how many and how long the oldest has waited, and no `sub`, pseudonym, nickname or e-mail; with none, no warning

## Execution

How the build is split, as asked by the user: at most 3 sub-agents in all (2 build, 1 reviews).

| Step | Who | Work |
| --- | --- | --- |
| 0. base | main session | branch `feat/lgpd`; commit the plan; module `account` with its `ModuleMetadata`, the migrations of the whole schema, the signatures of the export and erase contracts; committed before any agent starts |
| 1. parallel | agent A, own worktree | S1, criteria 1-6 |
| | agent B, own worktree | S2, criteria 7-11 |
| 2. integrate | main session | merge A and B, then all of S3, criteria 12-24 |
| 3. parallel | agent A resumed | S4, criteria 25-28 |
| | agent B resumed | S5, criteria 29-32 as first written |
| 4. review | agent C, fresh | the review of the skill, then one fix pass by the main session |
| 5. identity by hand | agent B resumed, on `feat/lgpd` | S5, criteria 29-34 |

- A and B are resumed in step 3, not replaced. In a new session, where they cannot be resumed, start one agent for S4 and one for S5 and still use one reviewer; ask the user first if that passes 3
- S3 is not split: one transaction across every module
- Each agent works only in its worktree under `.claude/worktrees/`, commits there, and neither merges nor pushes; its worktree starts from the last commit of `feat/lgpd`
- Expected conflicts: `openapi.json` (regenerate after each merge), `ApiException.CODES`, the rate limit route lists, `ModuleMetadata`, `.specs/STATE.md`
- Flyway: the base takes the numbers from V30; an agent that needs another migration reports it. Decisions: the next free number is AD-056, given out by the main session

## Out of scope

| Excluded | Why |
| --- | --- |
| Deleting someone else's account | user: "não pode" |
| Recognizing a banned user who signs up again | user chose to keep nothing (AD-054) |
| E-mail about the request or the deletion, and to the admin about what awaits | not in the first version; the user thinks of an e-mail system later |
| Screens | `packages/web` is Fase 4 |
| Correcting identity data | Keycloak's account console; forum data by `PATCH /me` |
| Logs and backups | deploy is Fase 4; to be decided there |
| Data protection officer, record of processing, legal basis, minors | duties of whoever operates the forum; the project is personal for now |
| `@nickname` written in other people's texts | user: leave as they are |
| A user deleted in Keycloak's console with no request in the API | known limitation: the API does not learn of it and keeps their data; the user asks through the API |
| Stopping an admin from deleting in Keycloak before the 7 days | the API has no say there; it lists only erased accounts, and deleting earlier takes away the chance to cancel |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| While the account waits | works normally; only an explicit cancel stops it | asked (13) | y |
| Reason a moderator wrote when removing content of a deleted account | erased with the text, 90 days after the removal | asked: user "1 b" (AD-055) | y |
| Reports other people made about the user's content | kept as they are | they belong to who wrote them | y |
| Open reports about content that is erased | stay in the queue, as for content deleted by its author today | asked: user "3 a" | y |
| Who caused a notification, in the export | left out | criterion 2 | y |
| File names of retained attachments | kept until the file goes | part of the evidence | y |
| Keycloak's own "delete account" action | stays disabled | asked: user "6 ok" | y |
| Export size | one response, no paging | forum-sized data; art. 19 allows an immediate answer | y |
| Who lists and confirms | `ADMIN` only, by two routes; a confirmation is not undone and only an erased account takes one | asked after the review, items 1 and 3 | y |
| How the admin learns of it | one warning an hour in the log, with no identifiers | asked after the review, item 2 | y |
| Confirming a deletion that was not done | accepted risk: the API cannot check without a credential; the person could then sign in again with a new profile | told before "pode atualizar o plano" | y |

**Open questions:** none - all resolved or logged above.

## Sources

- `request.md` - the user's messages and the two tables they answer
- `research.md` - the articles of the LGPD and of the Marco Civil that were read, and their limits
- `.specs/STATE.md` - AD-053, AD-054 and AD-055, the retention decisions
