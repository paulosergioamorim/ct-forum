# Review: phase-0-foundation (commits after a4467c3, HEAD c3e8a64, no uncommitted changes)

## Verdict

Phase 0 is substantially complete and works. All 29 acceptance criteria are met, with the deviations below. `./gradlew build` passes (26 tests, 0 failures, re-run with `cleanTest`). The Keycloak, login, Scalar and `/me` flows work in a real browser. There are two real problems and a few weaker points.

- P1 (real defect): framework 4xx errors are returned as `500 internal_error`.
- P2: the error body omits `type` and `detail`, which one-way door 3 in the plan lists.
- P2: the concurrency test (AC 19) does not detect a broken concurrency rule.

CI (AC 26) could not be run here. I only read the workflow file.

## How I checked

- Read the request ("implemente a fase 0 do ROADMAP.md"), the ROADMAP Phase 0 text (F0-S1..S6, "Atualizar CLAUDE.md", "Pronto quando") and all 29 plan criteria against the code, realm file, compose file, workflow and CLAUDE.md.
- Ran `./gradlew cleanTest test` against Testcontainers.
- Stack for live checks: a throwaway copy of the compose stack (project `rvtmp`, ports 5532/8280/8125/1125, built from the repo's compose file, realm file and init SQL). The API ran on 8080 pointed at it via `DB_URL` and `KEYCLOAK_ISSUER_URI`. The throwaway stack is removed with `down -v` and the API is stopped. The real dev stack and its data were not touched. Its containers are still up and `git status` is clean.
- Registration tests: Playwright-driven Chromium at 1280x800 against the throwaway Keycloak.
- Mutation tests: a copy of `packages/api` in the scratchpad. The repository was not modified.
- No captures exist (the plan says none), so there was no screen-versus-capture comparison. Scalar and Keycloak were exercised in the browser instead.

## Request and spec versus what was built

- **S1 (AC 1-4)**
  - `GET /health` gives 200 `{"status":"UP"}`.
  - Toolchain is Java 26 with Kotlin 2.4.21 and Spring Boot 4.2.0. AD-007 is recorded with the Java 27 rejection reason.
  - Group is `br.edu.ctforum` and `rootProject.name = "forum-api"`.
  - An unknown route gives 404 problem+json with `code` `not_found`, verified live.
- **S2 (AC 5-9)**
  - The compose file exposes Postgres 18-alpine, Keycloak 26.8 and Mailpit on the required ports. The realm is imported from the file.
  - Live registration through the browser:
    - `ana@uni.edu.br` is accepted and a "Verify email" message arrives in Mailpit.
    - `ana@gmail.com` and `ana@uni.edu.br.evil.com` are rejected with "Use seu e-mail institucional".
  - The new user has `STUDENT` through `default-roles-forum`.
  - Dev users have the right roles, and `forum-web` is public with PKCE `S256` and the two redirect URIs. Both are verified by the live login below.
  - Observation, not a defect: the registration form in Keycloak 26.8 has no password field. The user gets the required actions `VERIFY_EMAIL` and `UPDATE_PASSWORD`.
  - Weak spot: AC 8 says the users are "marcados como dev-only". The marking is only the realm displayName ("dev-only users and passwords"), with nothing on each user. The client `forum-e2e` is marked in its name.
- **S3 (AC 10-14)**
  - Live results:
    - `/me` without a token gives 401 with `WWW-Authenticate: Bearer` and `code` `unauthenticated`.
    - A junk bearer gives 401.
    - Student and moderator get 403 on `/admin/ping`, admin gets 200 `{"pong":true}`.
    - `KEYCLOAK_ISSUER_URI` is read from the environment and the default is tested.
  - `aud` is not validated, as specified.
  - The 500 test checks that neither the message nor a stack trace leaks.
- **S4 (AC 15-21)**
  - `/me` live returns `{"id","nickname","roles"}` with sorted roles and no prefix.
  - Table, index, entity and `ddl-auto=validate` match door 1.
  - Nickname rules are covered by unit and integration tests. The 30-character-name suffix case is covered by a unit test only.
  - Postgres comes from Testcontainers.
  - Gap: no test proves that the app fails to start when the schema diverges (AC 20). Only the Flyway version is asserted.
- **S5 (AC 22-25)**
  - `/v3/api-docs` contains the three routes, the `keycloak` authorizationCode scheme with `x-usePkce` SHA-256 and client `forum-web`, and the `ProblemDetail` schema with `code`.
  - Browser check of AC 23 (no capture, so 1280x800 only):
    - `/docs` renders Scalar.
    - Selecting the `keycloak` auth type shows the Auth URL, Token URL, Client ID `forum-web` and PKCE SHA-256.
    - Authorize opens a popup to Keycloak. Logging in as `student` gives token exchange 200.
    - "Test Request" on `/api/v1/me` returned 200 with the nickname in the page.
  - The auth type is not preselected ("No authentication selected" on load). One click selects it. This is acceptable.
  - AC 24 verified on the scratchpad copy: adding a route made `OpenApiContractTest` fail, and `updateOpenApi` followed by a re-run passed.
  - AC 25: 401, 403 (admin route only) and 500 are documented. `/me` has no 403, which is correct.
- **S6 (AC 26-29)**
  - AC 27 verified on the copy: a badly formatted file made `ktlintCheck` fail, and `ktlintFormat` fixed it.
  - `KeycloakLoginTest` gets a real token for `student` through `forum-e2e`, and `/me` returns 200 with `STUDENT`. Admin-API creation of `bob@gmail.com` and `eve@uni.edu.br.evil.com` gives 400, and `ana@uni.edu.br` gives 201.
  - CLAUDE.md has real directories, commands, Keycloak startup, environment variables and dev passwords. The "Status" section is replaced.
  - AC 26: the CI file exists with JDK 26 and `./gradlew build`. Not executed here, so CI "verde" is unverified.
- **ROADMAP "Pronto quando"**
  - Login in Scalar and a protected route: verified.
  - 401 without a token and 403 with the wrong role: covered by tests.
  - CI green: unverified.

## Problems

### 1. P1: framework client errors become 500 `internal_error`

- Where: `ApiExceptionHandler.unexpected` catches every `Exception` and answers 500. `HttpRequestMethodNotSupportedException`, `HttpMediaTypeNotAcceptableException` and similar 4xx exceptions are swallowed.
- Evidence, live:
  - `POST /health` returns 500 `{"status":500,"title":"Unexpected error","code":"internal_error"}`.
  - `POST /api/v1/me` (valid token) returns 500.
  - `DELETE /health` returns 500.
  - `GET /api/v1/me` with `Accept: text/xml` returns 500.
- Impact: wrong-method and wrong-Accept requests report a server fault and log an ERROR stack trace. Phase 1 body, validation and type-mismatch errors would also come out as 500.
- Spec: AC 14 limits 500 to unhandled exceptions. The `validation_failed` code is declared in door 3 and in the OpenAPI enum, but nothing in the code produces it. No test covers a 405, 400 or 406.
- Suggested fix: handle `ErrorResponse`-style exceptions (405, 406, 415, 400) with their own status, or extend `ResponseEntityExceptionHandler`. Add a test per case.

### 2. P2: error body lacks `type` and `detail` (door 3)

- Door 3 says problem+json "com `type`, `title`, `status`, `detail` e a propriedade `code`".
- Live body: `{"status":404,"title":"Resource not found","code":"not_found"}`. Same shape for 401 and 500.
- The OpenAPI `ProblemDetail` schema marks only `status`, `title` and `code` as required. No test asserts `type` or `detail`.
- Impact: the contract differs from the approved one-way door that Phase 1 is meant to build on.

### 3. P2: the concurrency test does not detect a broken concurrency rule (AC 19)

- Mutation: in the scratchpad copy I changed `ON CONFLICT DO NOTHING` to `ON CONFLICT (lower(nickname)) DO NOTHING`. Two same-sub requests can then hit a PK violation and a 500.
- Result: `MeTest` stayed green in 5 consecutive `cleanTest` runs.
- Cause: the two MockMvc calls rarely overlap. The `CountDownLatch` releases them together, but each is a few milliseconds long and a `findById` check precedes the insert.
- The implementation itself reads correct. Only the evidence is weak, so the criterion is not reliably guarded.
- Suggested fix: a deterministic test at the repository or service level, for example many threads or a barrier inside the transaction.

### 4. P3: smaller points

- A public route with a junk `Authorization: Bearer` header returns 401 (`GET /health` with `Bearer junk`). This is Spring's default and is not a spec violation.
- The production `JwtDecoderConfig` (lazy `SupplierJwtDecoder`, issuer location) is replaced by `TestJwtConfig` in security tests. The shared `JwtValidation.validator` is tested. Only `KeycloakLoginTest` exercises the real decoder, and only with a valid token.
- Scalar is configured with `"telemetry": true` (Scalar's default). Worth turning off for an internal university forum if unintended.
- The dev-only marking of users (AC 8) is only in the realm displayName.

## Would each named rule's test fail if the rule were wrong?

Mutations were run on a copy.

| Rule | Mutation | Result |
| --- | --- | --- |
| 401 on expired token (zero skew, AC 10) | `JwtTimestampValidator()` with the default 60s skew | `SecurityTest > expired token returns 401` FAILED. Test is effective. |
| 401 on wrong issuer (AC 10) | removed `JwtIssuerValidator` | `token from another issuer returns 401` FAILED. Effective. |
| 403 and RBAC (AC 11, 12) | removed the `/api/v1/admin/**` matcher | `student and moderator get 403` and `token without realm_access gets 403` FAILED. Effective. |
| Roles sorted, without prefix (AC 15) | removed `.sorted()` | `first call creates the profile ... sorted roles` FAILED. Effective. |
| OpenAPI contract (AC 24) | added a route without regenerating | `committed openapi json matches` FAILED. Effective. |
| ktlint (AC 27) | badly formatted file | `ktlintCheck` FAILED. Effective. |
| Concurrent first calls (AC 19) | `ON CONFLICT (lower(nickname))` | Not detected in 5 runs. Ineffective (problem 3). |
| Nickname generation and suffix (AC 16, 17) | not mutated | Read only. Unit tests assert exact outputs for each example in the spec, and `MeTest` asserts `taken_name_abcd` with case-insensitive matching. They would catch a wrong rule. |
| Realm email domain (AC 6, 28) | not mutated | `KeycloakLoginTest` asserts 201, 400 and 400 for the three spec examples against the real realm file. A missing or loose validator would fail. Also confirmed live in the browser. |
| Idempotent second call (AC 18) | not mutated | Test asserts a single row after two calls. Effective for sequential use. |
