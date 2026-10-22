# Qaryati

Qaryati is an API-centric platform for organizing and providing reliable information about Palestinian villages.

## Project Scope

The platform will manage:

- Village identity and alternative names
- Geographic information and nearby villages
- Population records and their sources
- History, heritage, agriculture, and public facilities
- User authentication and authorization
- Data provenance and audit records
- Integration with an external geographic API

## Team

- Insherah
- Raya
- Meera
- Masuod

## Technology Stack

- Java 21
- Spring Boot 4.1.1
- Maven
- PostgreSQL 17
- Spring Data JPA / Hibernate
- Flyway for database migrations
- Spring Security
- Docker and Docker Compose
- JUnit and Testcontainers
- REST API

## Project Status

Backend foundation implemented, including:

- Initial database schema and Flyway migrations
- Governorate and Village REST API endpoints
- Database integration tests
- Docker Compose setup for Spring Boot and PostgreSQL

Additional application features are under development.

Phase 2 adds shared REST error handling and validation infrastructure. See
[API errors and validation](docs/api-errors.md) for the contract, test commands,
Apidog checks, configuration and scope limits.

Phase 3 provides database-backed session authentication and opt-in local account
provisioning. See [Authentication](docs/authentication.md) for setup, login,
CSRF/cookie handling, logout, tests and limitations.

Phase 4 explicitly allowlists current routes, denies unmatched requests and enables
method authorization. See [Authorization](docs/authorization.md) for the current
permissions matrix, requirement sources, tests and deferred business policies.

Phase 5 adds public village details and paginated search plus protected village
create/replace/delete operations. The existing collection remains a JSON array.
See [Village API](docs/villages.md) for request/response contracts, the provisional
write policy, safe deletion, tests and a synthetic Apidog walkthrough.

Phase 6 adds restricted source management, village-source citations and atomic
audit history for village/source/provenance mutations. See
[Sources, provenance and auditing](docs/sources-provenance-audit.md) for contracts,
V2 migration, policy fallbacks, test isolation and the manual end-to-end scenario.

Phase 7 adds dated source-backed population claims, pending review, immutable
reviewed evidence and correction revisions, approved-only public history and
explicit competing-source alternatives. See [Population API](docs/population.md)
for the provisional policy, V3 legacy quarantine, expected versions, permissions,
audit guarantees, test evidence and manual Apidog walkthrough.

For current API integration, session/CSRF handling, setup, verification evidence,
remaining project work and team decisions, see the [Team handoff](docs/team-handoff.md).
This handoff prepares implemented modules for integration; it does not complete
the remaining project features.

## Getting Started with Docker

### Prerequisites

- Git
- Docker Desktop (running)

### Setup

**1.** Clone the repository or pull the latest changes from `main`.

**2.** Copy `.env.example` to `.env`:

`Copy-Item .env.example .env`

**3.** Open `.env` and replace `change_me` with a local database password.

**4.** Start the application and database:

`docker compose up -d --build`

**5.** Access the Village API:

http://localhost:8080/api/v1/villages

### Services

- Spring Boot API: `localhost:8080`
- PostgreSQL: `localhost:5433`

### Important Notes

- Never commit `.env` or database passwords to GitHub.
- Database data is stored in a persistent Docker volume.
- Preserve persistent data: do not delete database volumes to clean up tests or demonstrations.
- Stop containers without deleting data using `docker compose down`.
- If the database volume already exists, changing the password in `.env` alone will not change the existing PostgreSQL user's password.
