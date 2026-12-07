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

## Layout and local stack

- `packages/api` - the API. Commands, conventions and gotchas are in `packages/api/CLAUDE.md`.
- `packages/web` - the SPA. Commands, conventions (no `useEffect` without approval) and gotchas are in `packages/web/CLAUDE.md`.
- `packages/infra` - `docker-compose.yml` (Postgres 18-alpine with databases `forum` and `keycloak`, Keycloak 26.8, Mailpit, RustFS 1.0.7 with the private bucket `forum-attachments`, created with its CORS rule by `rustfs/init-bucket.sh`) and `keycloak/forum-realm.json` (realm `forum`) and `keycloak/theme/forum` (the login theme, mounted at `/opt/keycloak/themes/forum`).
- `README.md` has the user-facing quick start; this file and `packages/api/CLAUDE.md` are what you need to work in the repo.

Local stack: `docker compose -f packages/infra/docker-compose.yml up -d`. Keycloak is at http://localhost:8180 (admin/admin), realm `forum` is imported from `packages/infra/keycloak/forum-realm.json` only when it does not exist yet. Keycloak stores its data in the `keycloak` database of the same Postgres instance (created by `packages/infra/postgres/init-keycloak.sql`, which only runs on an empty data volume), so it survives container recreation; to re-import after editing the realm file run `docker compose -f packages/infra/docker-compose.yml down -v` (wipes the Postgres volume, API data included) or change the realm in the admin console. Clients: `forum-web` (public, PKCE S256, used by the SPA and the Scalar page), `forum-api` (bearer-only), `forum-e2e` (dev-only, direct access grants for tests; absent from `forum-realm.prod.json`, which is the realm production imports, AD-065). The API accepts only tokens whose `aud` has `forum-api`, which a mapper on `forum-web` and `forum-e2e` adds. The API holds no Keycloak credential: the user of a deleted account is removed by hand in the console and confirmed to the API (AD-062). Dev users `student`, `moderator`, `admin` (password = username). Registration requires an `@uni.edu.br` email (declarative user profile `pattern` validator).

## Architecture notes (intended)

- The SPA is a public client (Authorization Code + PKCE); never embed client secrets in it.
