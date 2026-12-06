# Security hardening

**Approved**: 2026-12-06 - user: "ok"
**Settled mid-build:** none
**Review:** sent at 913df30
**Fix pass:** done - the production realm file no longer carries the title of the development one ("Fórum universitário"); the criterion 13 example says 10 votes, as the test sends (the vote bucket is 60, so 120 could never be sent). Not changed: a test of the `forum-web` audience mapper, because no client can log in there without a browser and the production file has no test by the user's choice; its mapper block is the one of `forum-e2e`, which the real Keycloak test reads

## Problem

The API trusts more than it should. Its token check looks at the issuer and the expiry only, so any token the realm `forum` signs is accepted, whichever client asked for it; the client `forum-e2e`, which logs in with user and password straight at the token endpoint, lives in the same file as the real realm. The last security rule is `permitAll`, so everything outside `/api/v1/**` is public: today the whole description of the API at `/docs` and `/v3/api-docs`, tomorrow any route someone adds outside the prefix. The realm file is a development one (`sslRequired: none`, no protection against password guessing, users whose password is their name) and nothing separates it from a production one. And only writes and the export have a request limit: a signed-in user can read and search without bound.

When this ships, the API accepts only tokens issued for `forum-api`; nothing outside `/health` answers without a token unless a switch turns the docs on; reads and search have a limit high enough that nobody using the forum meets it; and the repository holds a realm file for production without the test client or sample users.

## Shape

This reuses the token validation, the authorization chain and the token-bucket limiter of `security`, the docs customizers of `docs` and the realm file of `infra`, instead of a second filter or a second realm mechanism. The rules that change an outcome (audience, who is public, who is limited) run in `security` and are reached by unit tests of the validator and the routes table and by integration tests over HTTP and a real Keycloak.

1. request with a token -> `security` (exists) - the decoder also checks that `aud` has `forum-api` (door 1)
2. `security` (exists) - authorization: only `/health` is public, and the docs when switched on (door 2)
3. `security` (exists) - the limiter counts reads and search per user, apart from writes and the export (door 3)
4. `docs` (exists) - registers `/docs` and `/v3/api-docs` only when switched on, and documents the new 429
5. `infra` (exists) - the realm files give `forum-web` the audience; a new production file leaves out the test client and the sample users (door 4)

```mermaid
sequenceDiagram
    participant C as client
    participant S as security (exists)
    participant D as docs (exists)
    participant I as infra (exists)
    C->>S: 1. token with aud forum-api
    S->>S: 2. only /health is public
    S->>S: 3. spend a read or search token
    S->>D: 4. docs only when switched on
    I-->>C: 5. realm issues the audience
```

**Changes underneath**

| Front | What changes |
| --- | --- |
| domain | a token is valid for the API only when its audience names it; before, the issuer was enough |
| stored data | nothing to migrate |
| readers | the web client (not built yet) meets 429 on reads; `openapi.json` documents it on every `GET` under `/api/v1` |
| operation | a signed-in dev session needs a new login after the realm file changes, and a dev Keycloak that already imported the realm needs `docker compose -f packages/infra/docker-compose.yml down -v` (it wipes the API data too) or the same change by hand in the console; production has to import `forum-realm.prod.json` and replace its example address |

Data: none - nothing stored is touched.

## Surface

| Route | In | Out | Status | Who |
| --- | --- | --- | --- | --- |
| `GET` and `HEAD /api/v1/**`, except `/api/v1/me/export` | unchanged | unchanged | adds 429 `rate_limited` with `Retry-After` | anyone signed in; MODERATOR and ADMIN are never limited; no token 401 |
| `GET /docs`, `GET /v3/api-docs` | unchanged | unchanged | 404 for a signed-in user and 401 for anyone else, unless switched on | anyone when switched on |
| any route outside `/api/v1` and `/health` | unchanged | unchanged | 401 without a token, 404 with one | nobody is anonymous |

## Landing

| One-way door | Literal shape | Alternative rejected |
| --- | --- | --- |
| 1. what the API accepts, which every client of Keycloak meets | `forum.security.audience` (default `forum-api`); the decoder rejects a token whose `aud` lacks it, with 401 `unauthenticated`; a protocol mapper `forum-api-audience` of type `oidc-audience-mapper` (`included.client.audience` = `forum-api`, access token only) on `forum-web` and `forum-e2e` | a client scope with the same mapper: listing `clientScopes` in a realm import may replace the built-in ones (`profile`, `roles`), a mapper on the client touches nothing else (decided while building S1). Checking `azp`, the client that asked: it would tie the API to one client and break the day a second client (a mobile app) calls it; no check: any client of the realm reaches the API |
| 2. what is public | `authorize("/health", permitAll)`, the docs paths permitted only while `forum.docs.enabled` is true, and `authorize(anyRequest, authenticated)` as the last rule; `forum.docs.enabled` is false by default and `bootRun` and the tests set it | `denyAll` for the rest: a signed-in user would get 403 where the API answers 404 today; keeping `permitAll`: a new route outside `/api/v1` is public by accident |
| 3. what a client gets after a burst | actions `READ` (`forum.rate-limit.read`: capacity 120, one token back every 250 ms) and `SEARCH` (capacity 30, 500 ms); `GET` and `HEAD` under `/api/v1/**` spend `READ`, `GET` and `HEAD /api/v1/posts/search` spend `SEARCH`, `/api/v1/me/export` keeps `EXPORT` | one limit for every read: the search runs a text query and would share the allowance of cheap reads; a per-IP limit: left to the proxy (Fase 4) |
| 4. where production gets its realm | `packages/infra/keycloak/forum-realm.prod.json`, beside the development file, with an example address to replace at deploy | one file with deploy-time placeholders: the two differ in structure (clients, users), not only in values |

- Doors 1 to 3 go to `.specs/STATE.md` as AD-065 and AD-066 in the first commit of the build
- Nothing else in this change is hard to reverse

## Criteria

### S1: the API accepts only tokens issued for it (P1)

A token signed by the realm for another client no longer reaches the API.

**Acceptance Criteria**

1. WHEN a request carries a token whose signature, issuer and expiry are valid and whose `aud` includes `forum-api` THEN the system SHALL serve it as before
   - `aud` `["forum-api"]` → served; `["forum-api", "account"]` → served; `"forum-api"` as a plain string, which the standard allows → served
2. IF the token has no `aud`, or one without `forum-api`, THEN the system SHALL answer 401 `unauthenticated` with `WWW-Authenticate: Bearer`
   - no `aud` → 401; `["account"]` → 401; `[]` → 401; an expired token with the right `aud` → 401, as before
3. The system SHALL read the audience from `forum.security.audience`
   - set to `other-api`: a token for `other-api` is served and one for `forum-api` is refused
4. WHEN a user signs in through `forum-web` or `forum-e2e` of the development realm THEN the access token SHALL carry `aud` `forum-api`, and the API SHALL serve it
   - read from a token of the real Keycloak, then used on `GET /api/v1/me` → 200

### S2: nothing is public by accident (P1)

Only what is meant to be open answers without a token.

**Acceptance Criteria**

5. WHILE `forum.docs.enabled` is false, the default, the system SHALL answer `GET /docs` and `GET /v3/api-docs` with 401 without a token and 404 with one
6. WHILE `forum.docs.enabled` is true the system SHALL answer them without a token, as before
   - `bootRun` and the integration tests set it
7. The system SHALL answer `GET /health` without a token, and any other route outside `/api/v1` without a token with 401 `unauthenticated`
   - `/health` → 200; `/`, `/actuator/health`, `/foo` → 401
8. WHEN a signed-in user asks for a route that does not exist THEN the system SHALL answer 404 `not_found`, as before
   - `/foo` with a token → 404; `/api/v1/foo` with a token → 404

### S3: reads and search have a roomy limit (P1)

Using the forum never meets the limit; a loop or a scraper does.

**Acceptance Criteria**

9. WHEN a user who is neither MODERATOR nor ADMIN makes `GET` or `HEAD` requests under `/api/v1/**`, outside the search and the export, THEN the system SHALL let 120 in a row pass and answer the 121st with 429 `rate_limited` and `Retry-After: 1`, and SHALL give back one token every 250 ms
   - 120 requests → all 200; the 121st → 429; 249 ms after it → 429; 250 ms after it → 200
10. WHEN the same kind of user searches THEN the system SHALL let 30 in a row pass and answer the 31st with 429, giving back one token every 500 ms, apart from the allowance of the other reads
    - 30 searches then a read → the read passes; 120 reads then a search → the search passes
11. The system SHALL keep the export on its own limit of 3 in a row and 1 every 20 minutes, spending no read token
12. WHILE the user is MODERATOR or ADMIN the system SHALL never answer 429 for a read or a search
13. The system SHALL NOT count a write against the read allowance, and SHALL count `HEAD` like `GET`
    - 10 `PUT` votes spend no read token; 120 `HEAD` requests then one `GET` → 429
14. WHEN a banned user reads or searches THEN the system SHALL count it like anyone else's, because the ban stops writes only; a write of theirs still answers 403 `user_banned` before any limit
    - banned, 120 reads → 200, the 121st → 429; a vote → 403 `user_banned`. Corrected while building: the criterion first said a banned user over the limit got 403 on reads, which the write gate never did
15. The system SHALL document 429 `rate_limited` with `Retry-After` on every `GET` operation under `/api/v1`, and on no operation outside the counted ones
    - `getPost` → 429 documented; `getHealth` → none; `exportMyData` → still documented

### S4: a realm file for production (P1)

Production starts from a realm that has nothing of development in it.

**Acceptance Criteria**

16. The system SHALL provide `packages/infra/keycloak/forum-realm.prod.json` with the roles `STUDENT`, `MODERATOR` and `ADMIN`, the clients `forum-web` (public, PKCE S256, with the audience scope) and `forum-api` (bearer-only), e-mail verification and the `@uni.edu.br` pattern of the development file
17. The production file SHALL NOT contain the client `forum-e2e` nor any user
18. The production file SHALL require TLS for outside addresses (`sslRequired: external`), turn on protection against password guessing and set a password policy
    - guessing protection: lockout after repeated failures; policy: minimum length of 10 and not equal to the username
19. The README SHALL say how production imports the file, that its example address has to be replaced, and that a development Keycloak needs a re-import after this change

These four criteria are checked by reading the file in the review; the user chose not to have a test for them.

## Out of scope

| Excluded | Why |
| --- | --- |
| A limit per IP | belongs to the proxy (Fase 4); the API limits per user |
| Limit for unsigned requests | there are none: everything but `/health` needs a token |
| Multi-factor sign-in, token lifetimes, the Keycloak admin console | decisions of whoever runs the Keycloak |
| Looking for access to other people's data (IDOR) in every service | not part of this change; the findings of the first look did not include it |
| Security headers, TLS and CORS | the proxy (Fase 4); the SPA and the API share one origin |
| A test for the production realm file | user: "primeira opção, mas sem um teste para isso" |

## Assumptions

| Assumption | Chosen default | Rationale | Confirmed? |
| --- | --- | --- | --- |
| The client `forum-e2e` | stays in the development file, left out of the production one | asked: "forum-e2e fica só para dev, não para produção" | y |
| Which tokens the API accepts | only those issued for it, by their audience | asked: "a api só deve aceitar tokens emitidos para ela mesma" | y |
| What is public | `/health`; the docs off by default, on for `bootRun` and the tests | asked, first option | y |
| Where the production realm lives | a file of its own, with an example address | asked, first option | y |
| Read limit | 120 in a row, one back every 250 ms; search 30 and 500 ms | asked, first options: "limite alto num intervalo curto, para evitar UX ruim" | y |
| MODERATOR and ADMIN | never limited on reads, as on writes and the export | the rule of the other limits, put in the question and accepted | y |
| `HEAD` counts like `GET` | yes | AD-058 | y |
| TLS in production | `external`: required for outside addresses, not for the private network between the proxy and the API | the proxy ends TLS | n |
| Guessing protection and password policy | lockout after repeated failures; minimum length 10, not the username | common defaults; tune at deploy | n |
| A token that already circulates | stops working at the next request, so everyone signs in again | the audience is checked on every request | y |

**Open questions:** none - all resolved or logged above.

## Sources

- `request.md` - the user's messages and the points they answer
- `.specs/STATE.md` - AD-005 (spec and errors), AD-010 and AD-057 (the write gate), AD-058 (`HEAD` counts), the rate limit of phase 3 (AD-022 for the clock)
- `packages/infra/keycloak/forum-realm.json` - the development realm this change leaves in place
