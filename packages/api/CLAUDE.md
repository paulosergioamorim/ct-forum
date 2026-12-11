# CLAUDE.md (packages/api)

API-only guidance: Spring Boot 4 + Kotlin (Gradle KTS, Java 26 toolchain per AD-007), package `br.edu.ctforum`, one package per domain module. The monorepo context and the workflow are in the root `CLAUDE.md`, and the local stack (Postgres, Keycloak, Mailpit) in `packages/infra/CLAUDE.md`.

## Commands

Run from `packages/api`:

| Task | Command |
| --- | --- |
| Run the API (needs the compose stack) | `./gradlew bootRun` |
| Build + all tests + lint + OpenAPI check | `./gradlew build` |
| All tests / one test | `./gradlew test` / `./gradlew test --tests '*MeControllerTest'` |
| Lint / autofix | `./gradlew ktlintCheck` / `./gradlew ktlintFormat` |
| Regenerate `openapi.json` after changing routes or docs | `./gradlew updateOpenApi` (commit the result; `test` fails when it is stale) |

Tests use Testcontainers (Postgres, Keycloak in `KeycloakLoginTest` and `KeycloakAccountDeletionTest` through `support.KeycloakServer`, RustFS in the suites annotated `@StorageIntegrationTest`), so Docker must be running; they do not need the compose stack.

Docs: Scalar at http://localhost:8080/docs, spec at `/v3/api-docs`, only while `forum.docs.enabled` is true (env `FORUM_DOCS_ENABLED`, false by default; `bootRun` and the tests turn it on, AD-066). Outside `/api/v1`, nothing but `/health` answers without a token.

Environment: `KEYCLOAK_ISSUER_URI` (default `http://localhost:8180/realms/forum`), `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (defaults point at the compose stack), `SERVER_PORT`, `STORAGE_ENDPOINT`, `STORAGE_PUBLIC_ENDPOINT` (address in the signed urls, default `STORAGE_ENDPOINT`), `SPRING_SECURITY_OAUTH2_RESOURCESERVER_JWT_JWK_SET_URI` (only when Keycloak is not reachable at the issuer's address), `STORAGE_REGION`, `STORAGE_BUCKET`, `STORAGE_ACCESS_KEY`, `STORAGE_SECRET_KEY`, `STORAGE_PATH_STYLE` (defaults point at the compose stack), `FORUM_DOCS_ENABLED` (default `false`), `FORUM_CORS_ALLOWED_ORIGINS` (comma-separated exact origins of the browsers allowed to call the API; default empty = none, `bootRun` sets `http://localhost:5173`, AD-075) and `FORUM_SECURITY_AUDIENCE` (default `forum-api`, AD-065).

Gotchas: Kotlin 2.4 does not support a Java 27 target yet (AD-007); ktlint 1.8.0 needs `kotlin-compiler-embeddable` pinned to 2.2.21 in `build.gradle.kts`; Spring Security 7 adds `FACTOR_*` authorities, so only `ROLE_*` authorities are roles.

## Conventions

- Controllers: put the version prefix at class level, `@RestController @RequestMapping("/api/v1")`, and keep only the rest of the path on the handler (`@GetMapping("/me")`). Never repeat `/api/v1` in a method mapping. `/health`, `/docs` and `/v3/api-docs` stay outside the prefix (plan phase-0 door 4).
- `openapi.json` feeds the generated web client, so every handler describes itself (AD-064): `@Operation(operationId = "<verbResource>")`, `@Tag(name = "<resource>")` on the controller (only a controller serving more than one resource puts `tags = [...]` on each `@Operation` instead) and `@ResponseStatus` for its success, 200 included. The `docs` customizers turn every 4xx into `ProblemDetail` and say what may be `null`. A property left out when null takes `@field:JsonInclude(NON_NULL)` on itself, not on the class. `OpenApiContractTest` fails on a route without a 2xx, on another response that is not a `ProblemDetail`, on a repeated or suffixed name and on a new route missing from its table of names.
- Errors of a route: the handler has one `@ApiResponse` for **every** 4xx it can answer, never one for a success. The description says when it happens and names each `code` in backticks (``"Unknown post (`post_not_found`)"``). Collect them from the whole path of the request: body validation (400 `validation_failed`), the policy, the service and what it calls in other units (the KDoc of their contracts lists the errors). Codes sharing a status go in one description. Do not declare 401, 429 or 500, which `docs` adds; nor 403 when it only means a missing role or a ban (added to writes and to `/moderation` and `/admin` routes), but a 403 with any other code is declared and then says every code of that status. A new or changed error updates the annotation and `openapi.json` in the same commit. This is checked in review, not by tests: do not write a test per route or module asserting which errors it declares.
- Contracts only in roots (AD-047, AD-048). A unit is a module (`account`, `attachment`, `profile`, `course`, `content`, `moderation`, `notification`, `security`, `shared`, `docs`, `health`) or a slice of `content` (`content.category`, `content.post`, `content.comment`). **To use another unit, read only the files in its root package**: its interfaces and data types, with results and errors in KDoc. The root holds only interfaces, data classes, enums, sealed data types, annotations and `const val` (exceptions: `ForumApiApplication`, `shared.UuidEntity`, `shared.ApiException`, `shared.subjectId`, `shared.isStaff`, `shared.limitOf`, `shared.nextCursor`, `shared.routedPath`). Everything else is in `<unit>.internal`, controllers included, and is seen by that unit alone. An interface `Foo` declares only what another unit calls; `FooImpl` in `internal` implements it (`class FooImpl(...) : Foo`) and the unit's own controller depends on `FooImpl`. A unit nobody calls has no interface. Tests and `db.migration` may use `internal`.
- Modules are coarse (AD-047), fed by events published through `shared.DomainEvents` (AD-035 to AD-038): cross-module references by id only, entities never cross a module boundary, batch lookup for another module's data, cross-module data types are `<Entity>Dto`.
- Each module declares what it may use in `<module>/ModuleMetadata.kt` (`@PackageInfo @ApplicationModule(allowedDependencies = [...])`, AD-050). A new dependency between modules is added there on purpose; a new module gets its own file, or it is unrestricted. The marker interface is read by Spring Modulith, so it has no caller and is not dead code.
- **No Hibernate associations.** Do not use `@OneToMany`, `@ManyToOne`, `@OneToOne`, `@ManyToMany` or `@ElementCollection`; reference other aggregates by id and load related data with batch/bulk repository queries (`IN (:ids)`, projections, one query per tree level) so a page costs a fixed number of statements, never one per row. An exception needs a justification in the plan or an AD (what it saves, why a batch loader does not, `LAZY`, statements counted by a test). `EntityAssociationTest` fails on any association not in its allow-list; the N+1 guards are the statement-count tests (`PostServiceFeed*Test`, `PostServiceSearchTest`, `ReportQueueServiceTest`).
  `ModularityTest` (Spring Modulith `verify()`) enforces the module boundaries; `ContractArchitectureTest` enforces what a root may hold, that `internal` stays in its unit (slices included) and the `Impl` naming. Its fixtures are in `src/test/kotlin/archfixture`.
- Tests (AD-046): unit tests (no Spring, no container) in `br.edu.ctforum.<module>`, integration tests in `br.edu.ctforum.integration.<module>`. `<Class>ControllerTest` goes through HTTP and keeps one successful call per route; `<Class>ServiceTest` calls the service bean against Testcontainers Postgres; no mocking library.
- Multi-line SQL/JPQL uses raw strings (`"""`), never `+` concatenation; no `trimIndent()` inside annotations.
- SQL, PL/pgSQL and JPQL keywords are upper case, in migrations, application code and tests: `SELECT id FROM table WHERE id = :id`. Table, column, entity, function and type names, and parameters, stay as declared (`SELECT count(*), value FROM post_vote`). Never edit an applied migration to restyle it: Flyway checks its checksum.
- A `CHECK` in a migration is a named table constraint, never an inline column one: `CONSTRAINT <table>_<column>_check CHECK (...)` (AD-085), so a later migration can `DROP CONSTRAINT` it without looking up the name the database gave.

## Architecture notes (intended)

- The API must trust Keycloak as the issuer (`issuer-uri` / JWT validation); authorization decisions should be derived from token claims/roles, not from a local user-credential store.
