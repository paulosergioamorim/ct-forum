# Repository Guidelines

## Product Context & Architecture

This repository is a Reddit-like community platform for the Technology Center of a university. Organize new functionality as vertical slices: each feature should keep its presentation endpoint, application logic, persistence, validation, and tests together in a feature package. Prefer a cohesive slice such as `topic/`, `comment/`, or `vote/` over global technical packages such as `controllers/`, `services/`, or `repositories/`. Shared infrastructure belongs in a separate common or configuration package only when it is genuinely reused.

The project uses a pragmatic vertical-slice layered architecture, not strict hexagonal or clean architecture. The domain model and persistence model intentionally overlap: domain entities are also JPA entities and may use Jakarta Persistence annotations. The application layer is allowed to depend directly on persistence repositories within the same feature slice; do not introduce ports, adapters, repository abstractions, or framework-free duplicate domain models unless the task explicitly requests an architectural migration.

Apply the following boundaries within each slice:

- `presentation/` handles HTTP, request validation, response DTOs, and endpoint mapping. Controllers must not contain business orchestration, inject repositories directly, or expose JPA entities as API responses.
- `application/` contains use-case coordination, business validation that spans entities, authorization workflows, and transaction boundaries. Application services may use the slice's persistence repositories directly and must not depend on HTTP request or response types.
- `domain/` contains the feature's entities and domain behavior. Because this project uses JPA entities as its domain model, persistence annotations are permitted here. Keep invariants and entity-specific rules close to the entities.
- `persistence/` contains Spring Data repositories and database access concerns. Repositories should not contain business rules.
- Tests should remain close to the feature slice and mirror the production package structure.
- AI integrations such as Ollama, embeddings, vector stores, prompts, and model telemetry are infrastructure concerns. Keep Spring AI clients and observability wiring outside the domain entities; application services may coordinate them when a feature requires AI behavior.

Skills are guidance, not a reason to reshape the architecture. Use the repository's selected Spring skills with these boundaries in mind. Do not apply hexagonal-architecture rules that require a framework-independent domain unless explicitly requested.

The selected local skills are `ai-observability`, `flyway-migrations`, `layered-architecture`, `problem-details-rfc9457`, `production-observability`, `rest-api-conventions`, `spring-ai-integration`, `spring-data-jpa`, `spring-security-jwt`, `testing-pyramid`, and `transactional-patterns`.

## Project Structure & Module Organization

This repository contains a Java 26 Spring Boot backend. Dependencies in `pom.xml` include Spring MVC, JPA, Security, Flyway, and Spring AI.

- `src/main/java/br/ufes/ct/ct_forum_backend/`: application entry point and vertical feature slices. Keep new feature packages beneath this root for component discovery. Presentation endpoints belong in each slice's `presentation/` package.
- `src/main/resources/application.properties`: application configuration. Add future Flyway migrations under `src/main/resources/db/migration/`.
- `src/test/java/br/ufes/ct/ct_forum_backend/`: tests, mirroring production packages.
- `compose.yaml`: local Ollama, PostgreSQL/pgvector, and Grafana LGTM services.
- `.mvn/`, `mvnw`, and `mvnw.cmd`: Maven wrapper configuration and launchers.
- `target/`: generated build output; do not commit it.

## Build, Test, and Development Commands

Install JDK 26 and use the Maven wrapper. Docker is needed for the Compose services. On Windows, substitute `mvnw.cmd` for `./mvnw`.

- `./mvnw spring-boot:run`: run the application with development dependencies, including Docker Compose integration.
- `docker compose up -d`: start backing services manually.
- `./mvnw test`: run the test suite.
- `./mvnw -Dtest=CtForumApplicationTests test`: run the existing application-context smoke test.
- `./mvnw clean verify`: compile, test, and package the executable JAR under `target/`.
- `docker compose down`: stop the local services.

## Coding Style & Naming Conventions

Match existing Java files: tab indentation, opening braces on the declaration line, and explicit imports. Use `PascalCase` for classes, `camelCase` for methods and fields, and `UPPER_SNAKE_CASE` for constants. Preserve the existing base package. No formatter or lint plugin is configured in `pom.xml`; avoid unrelated formatting changes.

## Testing Guidelines

Tests use JUnit Jupiter and Spring Boot test support. Keep tests beside the slice they cover when practical, and name test classes `*Tests` with descriptive method names. Add focused tests for new behavior; reserve `@SpringBootTest` for application-context integration checks. Context tests may require database and AI service configuration. No coverage threshold is configured.

## GitHub Flow & Branches

This repository uses GitHub Flow, not Git Flow. `main` is the only permanent branch. Create work branches from `main` and merge them back into `main` through a pull request. Name every branch with a singular action prefix: `<action>/<branch_name>`, for example `feat/user-profile`, `fix/jwt-expiration`, `doc/github-flow`, `refactor/auth-service`, `test/subforum-policy`, or `chore/update-dependencies`.

## Semantic Versioning

Use `MAJOR.MINOR.PATCH` in the backend version declared by `pom.xml`.

- Increment `PATCH` only for updates developers were forced to make, such as urgent maintenance or compatibility-preserving corrections.
- Increment `MINOR` for natural fixes and new features that preserve external API compatibility.
- Increment `MAJOR` only when the external API has a breaking compatibility change.

## Commit & Pull Request Guidelines

Use concise, imperative commit subjects such as `Add topic validation`. Keep changes focused. Pull requests should describe the behavior changed, link relevant issues, report validation commands and results, and explain any configuration or database migration requirements.

## Security & Configuration

Treat Compose credentials as local development values. Supply deployment secrets through the root `.env` file or external configuration; `.env` is ignored by Git. JWT authentication requires `app.auth.jwt.secret` as a Base64-encoded secret of at least 32 bytes. Compose publishes fixed local ports: PostgreSQL `5432`, Ollama `11434`, Grafana `3000`, and OTLP HTTP/gRPC `4318`/`4317`.
