# Request (verbatim)

quero fazer uma aplicação para um fórum de uma universidade (tipo um reddit), vou começar a implementar pela API em Spring Boot + Kotlin e utilizarei o KeyCloak com OAuth 2.0 + OpenID Connect (O Spring Boot como Resource Server). Me ajude a planejar um ROADMAP.md

Captures: none.

## Answers (grilling rounds 1-2; user: "sim para todas" unless noted)

- Q1 Users: restricted to institutional email domain; Keycloak registration + email verification; SSO federation later.
- Q2 Roles: STUDENT, MODERATOR, ADMIN from the JWT. Hybrid RBAC (coarse, at the edge) + ABAC (ownership, banned state) in the domain. Course restriction and edit window deferred to phase 2.
- Q3 Content: admin-created categories (optional course/discipline link); user-created subforums later.
- Q4 MVP core: threaded comments with depth limit, up/downvote, author edit + soft-delete, text-only posts.
- Q5 Moderation: direct removal + ban in MVP; reports + queue in phase 2.
- Q6 Infra: PostgreSQL + Flyway; docker-compose with Postgres + Keycloak (imported realm); API runs locally.
- Q7 Users in API: `user_profile` keyed by JWT `sub`, created on first access; PII stays in Keycloak.
- Q8 Roadmap shape: phases with vertical slices, done-criteria per phase; React front only as later milestone.
- OpenAPI via springdoc; viewer: Scalar (confirm module/version in phase 0).
- Q9 Code-first OpenAPI; generated spec committed and checked in CI.
- Q10 Spring MVC (servlet, JSON for the SPA) + JPA, Gradle Kotlin DSL.
- Q11 Package by domain module, pure testable policy per module, no full hexagonal.
- Q12 RFC 9457 ProblemDetail with stable `code`; UUID v7 public ids.
- Q13 Feed: `new` and `top` with cursor pagination in MVP; `hot` in phase 3.
- Q14 Search: not in MVP; phase 2 with Postgres full-text.
- Q15 Tests: unit on policies/rules; Testcontainers integration; `jwt()` for security tests; one e2e against Keycloak container for login.
- Q16 CI (GitHub Actions: build, tests, ktlint/detekt, OpenAPI check) in phase 0; deploy last phase, Docker image, no provider chosen.
- Out of MVP, listed as future roadmap items: rate limit/anti-spam, notifications, LGPD (account/data deletion).
