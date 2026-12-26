# AGENTS.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project

Monorepo for a student forum (Reddit-like) for a university. Three parts:

- **API**: Spring Boot + Kotlin, acting as an OAuth2 **resource server** (it validates JWTs; it does not issue tokens or handle login).
- **Identity provider**: Keycloak (authentication/users/roles live there, not in the API).
- **Web**: React + Vite SPA, which authenticates against Keycloak and calls the API with the access token.

## Workflow (tlc-spec-lean)

Feature work follows the `tlc-spec-lean` skill (Plan → Build slice by slice → Review by a fresh sub-agent). The skill is vendored in `.agents/skills/tlc-spec-lean/` (scripts run from there; `.claude` is a symlink to `.agents`, AD-113). Invoke it for any feature; do not skip the approved plan unless the change is under ~3 files with no one-way door.

- Artifacts live in `.specs/`: `STATE.md` (decision log, `AD-NNN`) and `features/<feature>/` (`request.md`, `plan.md`, `review.md`, `captures/`).
- Every `active` decision in `.specs/STATE.md` constrains new work: conform, or append a superseding entry.
- Save the user's request verbatim to `request.md` before anything else. After a compaction or new session, re-read the skill and resume from `.specs/` and git.
- Each slice is committed before the next. `git push` and deploys need an explicit go-ahead.
- Layout: projects live under `packages/` (AD-001).

## Packages

- `packages/api`: the API. Commands, conventions and gotchas in `packages/api/AGENTS.md`.
- `packages/web`: the SPA. Commands, conventions and gotchas in `packages/web/AGENTS.md`.
- `packages/infra`: local stack, Keycloak realm and login theme. How to start it and how authentication fits together in `packages/infra/AGENTS.md`.
- `packages/loadtest`: Gatling load tests (Kotlin). Commands and conventions in `packages/loadtest/AGENTS.md`.

`README.md` has the user-facing quick start.

## Code conventions

- Prefer the simplest code that works. Write plainly, with no abstraction, option or layer the task does not need.
- Avoid long chains of calls. Past two or three links, name the intermediate step with a variable or extract a small function; each line should say one thing.
- Name things for what they mean, not for how they are built. A good name removes the need for a comment; a comment explains *why*, never *what*.
- Keep functions short and with one job. Use early returns instead of deep nesting, and no boolean flags that switch behaviour.
- Do not repeat yourself once it is the third time, and not before. Two similar pieces of code are cheaper than the wrong abstraction.
- Make the smallest change the request needs: no drive-by refactors or reformatting of code you were not asked to touch.
- Handle only the errors that can happen and that you can act on. Never swallow an exception silently.
