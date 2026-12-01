# Project state

## Decisions

| ID | Decision | Rationale | Status | Date |
| --- | --- | --- | --- | --- |
| AD-001 | Monorepo: all projects live under `packages/` (`packages/api`, `packages/web`) | user preference to centralize in one folder | active | 2026-11-30 |
| AD-002 | API is Spring Boot + Kotlin acting as OAuth2 resource server; Keycloak is the identity provider; SPA is React + Vite | stack chosen by the user at project start | active | 2026-11-30 |
| AD-003 | Authorization is hybrid: RBAC at the edge (STUDENT/MODERATOR/ADMIN from JWT) + ABAC in the domain via one pure Policy per module | user confirmed in grilling (roadmap) | active | 2026-11-30 |
| AD-004 | Spring MVC + JPA, Gradle Kotlin DSL, PostgreSQL + Flyway; package by domain module | user confirmed (Q10, Q11) | active | 2026-11-30 |
| AD-005 | OpenAPI code-first (springdoc), Scalar viewer, spec committed and checked in CI; errors RFC 9457 ProblemDetail with stable `code`; public ids UUID v7 | user confirmed (Q9, Q12) | active | 2026-11-30 |
| AD-006 | API keeps `user_profile` keyed by JWT `sub`; PII stays in Keycloak. Boundary: identity data (email, name, password, roles) lives only in Keycloak and is never copied into the API; forum-owned data (nickname, bio, avatar, preferences, reputation, ban state) lives in `user_profile`. Keycloak's own Postgres database is never read by the API | user confirmed (Q7) | active | 2026-11-30 |
| AD-007 | JVM toolchain Java 26; Spring Boot 4.2.0, Kotlin 2.4.21 (stable; 2.5.0 still RC), Gradle 9.9.3. Java 27 tried first and rejected: Kotlin 2.4.21 reports "does not yet support 27 JDK target" and the build fails with inconsistent JVM targets (compileJava 27 vs compileKotlin 26). Revisit when Kotlin supports 27. | user rule "se não tiver compatibilidade com o Kotlin, utilize a 26" + "versões mais recentes possíveis" | active | 2026-11-30 |
