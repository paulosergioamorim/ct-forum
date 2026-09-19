# Repository Guidelines

## Project Structure & Module Organization

This repository contains a Java 26 Spring Boot backend. Dependencies in `pom.xml` include Spring MVC, JPA, Security, Flyway, and Spring AI.

- `src/main/java/br/ufes/ct/ct_forum_backend/`: application code and the `CtForumApplication` entry point. Keep new packages beneath this root for component discovery.
- `src/main/resources/application.properties`: application configuration. Add future Flyway migrations under `src/main/resources/db/migration/`.
- `src/test/java/br/ufes/ct/ct_forum_backend/`: tests, mirroring production packages.
- `compose.yaml`: local Ollama and PostgreSQL/pgvector services.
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

Tests use JUnit Jupiter and Spring Boot test support. Name test classes `*Tests` and use descriptive method names. Add focused tests for new behavior; reserve `@SpringBootTest` for application-context integration checks. Context tests may require database and AI service configuration. No coverage threshold is configured.

## Commit & Pull Request Guidelines

Git history is unavailable in this workspace, so existing commit conventions cannot be verified. Use concise, imperative subjects such as `Add topic validation`. Keep changes focused. Pull requests should describe the behavior changed, link relevant issues, report validation commands and results, and explain any configuration or database migration requirements.

## Security & Configuration

Treat Compose credentials as local development values. Supply deployment secrets through environment variables or external configuration. Compose publishes dynamically assigned host ports; inspect them with `docker compose ps` when connecting manually.
