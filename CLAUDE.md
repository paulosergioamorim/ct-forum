# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Monorepo for a student forum (Reddit-like) for a university. Three parts:

- **API**: Spring Boot + Kotlin, acting as an OAuth2 **resource server** (it validates JWTs; it does not issue tokens or handle login).
- **Identity provider**: Keycloak (authentication/users/roles live there, not in the API).
- **Web**: React + Vite SPA, which authenticates against Keycloak and calls the API with the access token.

## Workflow (tlc-spec-lean)

Feature work follows the `tlc-spec-lean` skill (Plan → Build slice by slice → Review by a fresh sub-agent). The skill is vendored in `.claude/skills/tlc-spec-lean/` (scripts run from there). Invoke it for any feature; do not skip the approved plan unless the change is under ~3 files with no one-way door.

- Artifacts live in `.specs/`: `STATE.md` (decision log, `AD-NNN`) and `features/<feature>/` (`request.md`, `plan.md`, `review.md`, `captures/`).
- Every `active` decision in `.specs/STATE.md` constrains new work: conform, or append a superseding entry.
- Save the user's request verbatim to `request.md` before anything else. After a compaction or new session, re-read the skill and resume from `.specs/` and git.
- Each slice is committed before the next. `git push` and deploys need an explicit go-ahead.
- Layout: projects live under `packages/` (AD-001).

## Layout and commands

- `packages/api` - Spring Boot 4 + Kotlin (Gradle KTS, Java 26 toolchain per AD-007), package `br.edu.ctforum`, one package per domain module.
- `packages/infra` - `docker-compose.yml` (Postgres 18-alpine with databases `forum` and `keycloak`, Keycloak 26.8, Mailpit) and `keycloak/forum-realm.json` (realm `forum`).
- `README.md` has the user-facing quick start; this section is what you need to work in the repo.

Run from `packages/api`:

| Task | Command |
| --- | --- |
| Run the API (needs the compose stack) | `./gradlew bootRun` |
| Build + all tests + lint + OpenAPI check | `./gradlew build` |
| All tests / one test | `./gradlew test` / `./gradlew test --tests '*MeTest'` |
| Lint / autofix | `./gradlew ktlintCheck` / `./gradlew ktlintFormat` |
| Regenerate `openapi.json` after changing routes or docs | `./gradlew updateOpenApi` (commit the result; `test` fails when it is stale) |

Tests use Testcontainers (Postgres, and Keycloak in `KeycloakLoginTest`), so Docker must be running; they do not need the compose stack.

Local stack: `docker compose -f packages/infra/docker-compose.yml up -d`. Keycloak is at http://localhost:8180 (admin/admin), realm `forum` is imported from `packages/infra/keycloak/forum-realm.json` only when it does not exist yet. Keycloak stores its data in the `keycloak` database of the same Postgres instance (created by `packages/infra/postgres/init-keycloak.sql`, which only runs on an empty data volume), so it survives container recreation; to re-import after editing the realm file run `docker compose -f packages/infra/docker-compose.yml down -v` (wipes the Postgres volume, API data included) or change the realm in the admin console. Clients: `forum-web` (public, PKCE S256, used by the SPA and the Scalar page), `forum-api` (bearer-only), `forum-e2e` (dev-only, direct access grants for tests). Dev users `student`, `moderator`, `admin` (password = username). Registration requires an `@uni.edu.br` email (declarative user profile `pattern` validator).

Docs: Scalar at http://localhost:8080/docs, spec at `/v3/api-docs`.

API environment: `KEYCLOAK_ISSUER_URI` (default `http://localhost:8180/realms/forum`), `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (defaults point at the compose stack), `SERVER_PORT`.

Gotchas: Kotlin 2.4 does not support a Java 27 target yet (AD-007); ktlint 1.8.0 needs `kotlin-compiler-embeddable` pinned to 2.2.21 in `build.gradle.kts`; Spring Security 7 adds `FACTOR_*` authorities, so only `ROLE_*` authorities are roles.

## Conventions

- Controllers: put the version prefix at class level, `@RestController @RequestMapping("/api/v1")`, and keep only the rest of the path on the handler (`@GetMapping("/me")`). Never repeat `/api/v1` in a method mapping. `/health`, `/docs` and `/v3/api-docs` stay outside the prefix (plan phase-0 door 4).

- Modules and entity relationships follow AD-008 in `.specs/STATE.md`: coarse modules (`profile`, `content`, `moderation`), cross-module references by id only, entities never cross a module boundary, batch lookup for another module's data.
  `ModularityTest` (Spring Modulith `verify()`) enforces the boundaries and `internal` subpackages; cross-module types are `<Entity>Dto` (AD-009).

## Architecture notes (intended)

- The API must trust Keycloak as the issuer (`issuer-uri` / JWT validation); authorization decisions should be derived from token claims/roles, not from a local user-credential store.
- The SPA is a public client (Authorization Code + PKCE); never embed client secrets in it.
