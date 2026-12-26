# AGENTS.md (packages/api)

API-only guidance: Spring Boot 4 + Kotlin (Gradle KTS, Java 26 toolchain per AD-007), package `br.edu.ctforum`, one package per feature slice (AD-111). The monorepo context and the workflow are in the root `AGENTS.md`, and the local stack (Postgres, Keycloak, Mailpit) in `packages/infra/AGENTS.md`.

## Commands

Run from `packages/api`:

| Task | Command |
| --- | --- |
| Run the API (needs the compose stack) | `./gradlew bootRun` |
| Build + all tests + lint + `openapi.json` written anew | `./gradlew build` |
| All tests / one test | `./gradlew test` / `./gradlew test --tests '*MeControllerTest'` |
| Lint / autofix | `./gradlew ktlintCheck` / `./gradlew ktlintFormat` |
| Regenerate `openapi.json` after changing routes or docs, and check the API against it | `./gradlew test --tests '*ApiContractTest'` (commit the file; the CI fails when it is stale) |

Tests use Testcontainers (Postgres, Mailpit through `support.MailpitServer`, Keycloak in `KeycloakLoginTest` and `KeycloakAccountDeletionTest` through `support.KeycloakServer`, RustFS in the suites annotated `@StorageIntegrationTest` or `@ServerIntegrationTest`, the one with a real port), so Docker must be running; they do not need the compose stack.

Docs: Scalar at http://localhost:8080/docs, spec at `/v3/api-docs`, only while `forum.docs.enabled` is true (env `FORUM_DOCS_ENABLED`, false by default; `bootRun` and the tests turn it on, AD-066). Outside `/api/v1`, nothing but `/health` answers without a token.

Environment: `KEYCLOAK_ISSUER_URI` (default `http://localhost:8180/realms/forum`), `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (defaults point at the compose stack), `SERVER_PORT`, `STORAGE_ENDPOINT`, `STORAGE_PUBLIC_ENDPOINT` (address in the signed urls, default `STORAGE_ENDPOINT`), `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWK_SET_URI` (only when Keycloak is not reachable at the issuer's address), `STORAGE_REGION`, `STORAGE_BUCKET`, `STORAGE_ACCESS_KEY`, `STORAGE_SECRET_KEY`, `STORAGE_PATH_STYLE` (defaults point at the compose stack), `FORUM_DOCS_ENABLED` (default `false`), `FORUM_CORS_ALLOWED_ORIGINS` (comma-separated exact origins of the browsers allowed to call the API; default empty = none, `bootRun` sets `http://localhost:5173`, AD-075) and `FORUM_SECURITY_AUDIENCE` (default `forum-api`, AD-065), `MAIL_HOST` and `MAIL_PORT` (SMTP, default Mailpit `localhost:1025`), `FORUM_EMAIL_FROM` (default `no-reply@uni.edu.br`), `FORUM_WEB_URL` (where the web app is served, for the links in emails, no trailing slash; default `http://localhost:5173`, so a deploy must set it), `KEYCLOAK_MAILER_CLIENT_ID`, `KEYCLOAK_MAILER_CLIENT_SECRET` (defaults match the dev realm) and `KEYCLOAK_MAILER_REALM_URI` (default the issuer; set it when the API reaches Keycloak at another address, AD-107).

Gotchas: Kotlin 2.4 does not support a Java 27 target yet (AD-007); ktlint 1.8.0 needs `kotlin-compiler-embeddable` pinned to 2.2.21 in `build.gradle.kts`; Spring Security 7 adds `FACTOR_*` authorities, so only `ROLE_*` authorities are roles.

## Conventions

- Controllers: put the version prefix at class level, `@RestController @RequestMapping("/api/v1")`, and keep only the rest of the path on the handler (`@GetMapping("/me")`). Never repeat `/api/v1` in a method mapping. `/health`, `/docs` and `/v3/api-docs` stay outside the prefix (plan phase-0 door 4).
- `openapi.json` feeds the generated web client, so every handler describes itself (AD-064): `@Operation(operationId = "<verbResource>")`, `@Tag(name = "<resource>")` on the controller (only a controller serving more than one resource puts `tags = [...]` on each `@Operation` instead) and `@ResponseStatus` for its success, 200 included. The `docs` customizers turn every 4xx into `ProblemDetail` and say what may be `null`. A property left out when null takes `@field:JsonInclude(NON_NULL)` on itself, not on the class. `ApiContractTest` writes the file and runs Schemathesis over every route of it (AD-114, settings in `src/test/resources/schemathesis.toml`): it fails on a 5xx, on an answer the file does not describe, on input accepted against the schema and on a route that answers without its token. A new route needs no edit there. The run has no data of its own, so a route that needs an existing post, user or file never succeeds in it: its success body is checked only by the tests of its slice. Nothing checks names and tags but review.
- Errors of a route: the handler has one `@ApiResponse` for **every** 4xx it can answer, never one for a success. The description says when it happens and names each `code` in backticks (``"Unknown post (`post_not_found`)"``). Collect them from the whole path of the request: body validation (400 `validation_failed`), the policy, the service and what it calls in other slices (the KDoc of their services lists the errors). Codes sharing a status go in one description. Do not declare 401, 415, 429 or 500, which `docs` adds, nor a 400 that only means an id that is not a UUID; nor 403 when it only means a missing role or a ban (added to writes and to `/moderation` and `/admin` routes), but a 403 with any other code is declared and then says every code of that status. A new or changed error updates the annotation and `openapi.json` in the same commit. `ApiContractTest` fails on an undeclared status it happens to meet; the codes, and the states it does not reach, are checked in review. Do not write a test per route or slice asserting which errors it declares.
- **Slices** (AD-111): every class sits in `<slice>.http`, `<slice>.core`, `<slice>.persistence` or `<slice>.client`, and a slice has only the folders it uses. `content` holds three slices, `content.post`, `content.comment` and `content.category`, and what they share in `content.core`.
  - `http`: controllers, filters, request bodies.
  - `core`: services, policies, jobs and the data types a service answers with: `*Response` is an answer of a route, `*Dto` is what another slice reads.
  - `persistence`: entities and repositories.
  - `client`: what talks to Keycloak, SMTP or S3 (only `email` and `attachment`).
- `shared` is a library, not a slice, split by subject: `shared.{error,paging,markdown,web,entity,config}`. Code goes there only when several slices use it.
- `SliceArchitectureTest` enforces the layout, and proves each rule on the classes of `src/test/kotlin/layoutfixture`, which break it. A new rule needs its own breaking class there.
  - `http` is used by no other folder and never uses `persistence`. `persistence` uses enums and data classes of `core`, never a bean.
  - A slice uses only `core` of another, so entities never leave their slice: refer to them by id and load many with one batch lookup of the other service.
  - The top-level slices form no cycle, and neither do the parts of `shared`, which uses no slice.
  - It does not see a `const val` of another slice, because the compiler inlines it: do not take one from a closed folder.
- No interface with a single implementation: inject the class. The exceptions are the repositories and `EmailSender`, which the tests replace.
- A slice calls the service of another directly, in the same transaction; there are no domain events (AD-112). `content` and `moderation` call `NotificationService` and give it all the email says, because `notification` never reads `content`. `inbox` serves `/notifications` and joins the two.
- **To send an email**, call `EmailOutbox.store` or `storeForAdmins` in the transaction that causes it (AD-112), never `EmailSender`. `actorSub` is the account the text tells of, so that erasing it deletes the email; null when it tells of none. A new `EmailType` needs a migration that recreates `email_type_preference_type_check`.
- `EmailOutboxJob` runs every 5 seconds inside the test contexts too, so an email can leave at any moment of a test. Wait for the send (`sendEmails()` of `NotificationSupport`) or build an outbox and a job with a clock of their own, as `EmailOutboxFixture` does.
- **No Hibernate associations.** Do not use `@OneToMany`, `@ManyToOne`, `@OneToOne`, `@ManyToMany` or `@ElementCollection`; reference other aggregates by id and load related data with batch/bulk repository queries (`IN (:ids)`, projections, one query per tree level) so a page costs a fixed number of statements, never one per row. An exception needs a justification in the plan or an AD (what it saves, why a batch loader does not, `LAZY`, statements counted by a test). `EntityAssociationTest` fails on any association not in its allow-list; the N+1 guards are the statement-count tests (`PostServiceFeed*Test`, `PostServiceSearchTest`, `ReportQueueServiceTest`), whose counts leave out the scheduled jobs (`support.RequestStatistics`).
- Tests (AD-046): unit tests (no Spring, no container) in `br.edu.ctforum.<slice>`, integration tests in `br.edu.ctforum.integration.<slice>`. `<Class>ControllerTest` goes through HTTP and keeps one successful call per route; `<Class>ServiceTest` calls the service bean against Testcontainers Postgres; no mocking library.
- Multi-line SQL/JPQL uses raw strings (`"""`), never `+` concatenation; no `trimIndent()` inside annotations.
- SQL, PL/pgSQL and JPQL keywords are upper case, in migrations, application code and tests: `SELECT id FROM table WHERE id = :id`. Table, column, entity, function and type names, and parameters, stay as declared (`SELECT count(*), value FROM post_vote`). Never edit an applied migration to restyle it: Flyway checks its checksum.
- A `CHECK` in a migration is a named table constraint, never an inline column one: `CONSTRAINT <table>_<column>_check CHECK (...)` (AD-085), so a later migration can `DROP CONSTRAINT` it without looking up the name the database gave.

## Architecture notes (intended)

- The API must trust Keycloak as the issuer (`issuer-uri` / JWT validation); authorization decisions should be derived from token claims/roles, not from a local user-credential store.
