# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Monorepo for a student forum (Reddit-like) for a university. Three parts:

- **API**: Spring Boot + Kotlin, acting as an OAuth2 **resource server** (it validates JWTs; it does not issue tokens or handle login).
- **Identity provider**: Keycloak (authentication/users/roles live there, not in the API).
- **Web**: React + Vite SPA, which authenticates against Keycloak and calls the API with the access token.

## Workflow (tlc-spec-lean)

Feature work follows the `tlc-spec-lean` skill (Plan → Build slice by slice → Review by a fresh sub-agent). Invoke it for any feature; do not skip the approved plan unless the change is under ~3 files with no one-way door.

- Artifacts live in `.specs/`: `STATE.md` (decision log, `AD-NNN`) and `features/<feature>/` (`request.md`, `plan.md`, `review.md`, `captures/`).
- Every `active` decision in `.specs/STATE.md` constrains new work: conform, or append a superseding entry.
- Save the user's request verbatim to `request.md` before anything else. After a compaction or new session, re-read the skill and resume from `.specs/` and git.
- Each slice is committed before the next. `git push` and deploys need an explicit go-ahead.
- Layout: projects live under `packages/` (AD-001).

## Status

The repository was empty when this file was generated (no code, no commits, no README). Directory layout, build commands and test commands are not yet defined. Once the scaffolding exists, update this file with:

- the real directory names for the API and the SPA
- build / run / lint / single-test commands for each
- how to start Keycloak locally (realm name, clients, imported realm file) and the env vars/properties the API and SPA need to point at it

## Architecture notes (intended)

- The API must trust Keycloak as the issuer (`issuer-uri` / JWT validation); authorization decisions should be derived from token claims/roles, not from a local user-credential store.
- The SPA is a public client (Authorization Code + PKCE); never embed client secrets in it.
