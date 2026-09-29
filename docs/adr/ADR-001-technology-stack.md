
# ADR-001: Adopt Java 21, Spring Boot, and PostgreSQL

- **Status:** Accepted for the core technology stack; implementation details pending
- **Date:** To be confirmed by the team
- **Decision makers:** Qaryati development team

## Context

Qaryati is an API-centric platform for organizing and retrieving information about Palestinian villages. Its backend must support structured village records, geographic information, dated population records, historical and heritage content, sources, permissions, and audit history.

The project requires a maintainable backend, a relational database, versioned REST APIs, validation, authentication and authorization, testing, and reproducible deployment.

The team needs a technology stack that supports these requirements and can be developed collaboratively within the project schedule.

## Decision

The team will use the following core technology stack:

| Area | Decision |
| --- | --- |
| Programming language | Java 21 |
| Backend framework | Spring Boot |
| Build tool | Maven with Maven Wrapper |
| Relational database | PostgreSQL |
| ORM and persistence | Spring Data JPA / Hibernate |
| Database migrations | Flyway |
| Security framework | Spring Security |
| API specification | OpenAPI |
| Testing | JUnit and Spring Boot Test |
| Database integration testing | Testcontainers, where useful |
| Load testing | k6 |
| Local deployment | Docker and Docker Compose |

The backend will expose versioned REST APIs under `/api/v1/...`.

Spring Data JPA will support routine persistence operations. Selected native SQL queries may be used where justified by query requirements or measured performance.

Database schema changes will be managed through versioned Flyway migrations rather than manual changes to shared databases.

## Alternatives considered

The following are reasonable alternatives for the team to document and discuss. This ADR does not claim that the team performed a formal benchmark or evaluation of them.

| Area | Selected option | Alternative |
| --- | --- | --- |
| Backend framework | Spring Boot | Another Java backend framework |
| Database | PostgreSQL | Another relational database |
| Persistence | Spring Data JPA / Hibernate | JDBC-based persistence |
| Schema migrations | Flyway | Another migration tool or manual SQL scripts |
| Build tool | Maven | Gradle |

The team selected the stated stack as its implementation baseline. Detailed comparative evaluation of alternatives was not recorded.

## Consequences

### Positive consequences

- The project has a consistent language, framework, and build process for team development.
- PostgreSQL supports the relational model described in `docs/database.md`.
- Spring Data JPA can reduce repetitive persistence code for standard operations.
- Flyway provides a versioned history of database schema changes.
- Spring Security provides a framework for implementing the project's authentication and authorization requirements.
- Docker Compose can provide a reproducible local environment for the backend and database.

### Trade-offs and risks

- The team must agree on consistent package structure, coding conventions, and dependency versions.
- JPA entity relationships and generated queries require review to avoid unnecessary database access.
- Database migrations require coordination because they affect all developers.
- Security configuration must be tested; using Spring Security does not automatically make the application secure.
- Native SQL queries may introduce database-specific behavior and require dedicated tests.
- Container-based integration tests require a suitable local or CI environment.

## Implementation guidance

1. Use the Maven Wrapper so developers and CI use a consistent build entry point.
2. Keep environment-specific configuration and secrets out of committed source code.
3. Define request and response DTOs instead of exposing persistence entities directly through the API.
4. Apply input validation and consistent API error handling.
5. Manage PostgreSQL schema changes through Flyway.
6. Use automated tests for domain rules, API behavior, authorization, and persistence.
7. Document the setup and startup commands in the repository README.

## Decisions still open

This ADR does not finalize:

- The exact Spring Boot version and dependency versions.
- The authentication mechanism and final role/permission model.
- The external geographic API provider.
- The final caching and retry policies.
- The exact CI pipeline and production hosting approach.

These decisions must be recorded in the relevant architecture documentation or subsequent ADRs.

## Related documents

- `docs/requirements.md`
- `docs/use-cases.md`
- `docs/database.md`
- `docs/architecture.md`
