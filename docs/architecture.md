
# Qaryati — Software Architecture

**Project:** Qaryati — Palestinian Villages Knowledge Platform  
**Status:** Initial architecture draft for team review  
**Basis:** `docs/requirements.md`, `docs/use-cases.md`, and `docs/database.md`

## 1. Architecture overview

Qaryati is an API-centric backend for structured information about Palestinian villages. The system supports village identity, geography, dated population records, history and heritage, agriculture and community facilities, sources, permissions, and audit history.

The team has selected a **Modular Monolith** architecture. The application will be deployed as one Spring Boot application, while its internal code will be organized into modules with clear responsibilities and controlled dependencies.

This choice is a team implementation decision, not a specific architecture mandated by the course assignment.

A frontend is not required for the initial project scope. Clients will interact with the backend through versioned REST APIs.

## 2. Technology stack

| Area | Selected technology |
| --- | --- |
| Language | Java 21 |
| Backend framework | Spring Boot |
| Build tool | Maven with Maven Wrapper |
| Database | PostgreSQL |
| ORM and persistence | Spring Data JPA / Hibernate |
| Database migrations | Flyway |
| Security | Spring Security |
| API documentation | OpenAPI / Swagger UI, subject to course approval if needed |
| Unit and integration testing | JUnit, Spring Boot Test, and Testcontainers where useful |
| Load testing | k6 |
| Deployment | Docker and Docker Compose |
| Collaboration | GitHub feature branches and Pull Requests |

Current implementation uses Java21, Spring Boot4.1.1 (pom.xml) and database-backed
server sessions with CSRF (ADR-003). [Team handoff](team-handoff.md) distinguishes
implemented APIs/evidence from the conceptual future modules below. As of 2026-11-26
OpenAPI/Swagger UI (springdoc 3.2) is served at `/swagger-ui.html`, k6 scripts are in
`perf/`, and Spring Cache uses Caffeine. Performance results are not yet recorded
(see [performance.md](performance.md)).

## 3. High-level architecture

```mermaid
flowchart TD
    CLIENT[API Client / Swagger UI] --> API[Versioned REST API]

    subgraph APP[Qaryati Spring Boot Application]
        API --> SECURITY[Authentication and Authorization]
        SECURITY --> MODULES[Application Modules]

        MODULES --> VILLAGES[Villages and Search]
        MODULES --> POPULATION[Population]
        MODULES --> HISTORY[History and Heritage]
        MODULES --> GEO[Geography and External Integration]
        MODULES --> USERS[Users and Permissions]
        MODULES --> SOURCES[Sources and Audit]
    end

    VILLAGES --> DB[(PostgreSQL)]
    POPULATION --> DB
    HISTORY --> DB
    GEO --> DB
    USERS --> DB
    SOURCES --> DB

    GEO --> PROVIDER[External Geo / Mapping API]
```

The diagram shows logical responsibilities, not separate deployed services. All implemented application modules run within the same Spring Boot process. History/heritage, the geography module with its external provider (OpenStreetMap Nominatim) and Swagger UI are now implemented.

### 3.1 Request pipeline (implemented)

```mermaid
flowchart LR
    C[Client] --> RC[RequestCorrelationFilter<br/>X-Request-Id → MDC]
    RC --> CTX
    subgraph SEC[Spring Security filter chain]
        direction LR
        CTX[Security context] --> RL[RateLimitFilter<br/>login / writes → 429]
        RL --> CORS[CORS allow-list]
        CORS --> CSRF[CSRF] --> LOGIN[Form login] --> AUTHZ[Route authorization]
    end
    AUTHZ --> MVC[Controllers]
    MVC --> SVC[Services<br/>@PreAuthorize, @Transactional, @Cacheable]
    SVC --> CACHE[(Caffeine)]
    SVC --> DB[(PostgreSQL)]
    SVC --> GEO[GeocodingProvider port]
    GEO --> NOM[Nominatim adapter<br/>timeouts, retry, 1 req/s, cache]
    NOM --> OSM[(nominatim.openstreetmap.org)]
```

Errors from filters (`SecurityProblemSupport`) and MVC (`ApiExceptionHandler`) share
one RFC 9457 ProblemDetail format that includes `requestId`.

## 4. Internal module structure

Each module should follow a layered structure where appropriate:

```text
module-name/
├── api/
│   ├── controller/
│   └── dto/
├── application/
│   └── service/
├── domain/
│   └── model/
└── infrastructure/
    ├── persistence/
    └── integration/
```

The exact Java package structure may differ between modules. The purpose is to separate HTTP handling, application workflows, domain rules, and infrastructure concerns.

### 4.1 API layer

The API layer:

- Exposes versioned REST endpoints under `/api/v1/...`.
- Accepts and validates request DTOs.
- Delegates use-case execution to application services.
- Returns response DTOs and appropriate HTTP status codes.
- Uses a consistent structured error format.

Controllers should not contain database queries or complex business rules.

### 4.2 Application layer

The application layer:

- Coordinates use cases and application workflows.
- Checks operation-specific permissions where needed.
- Defines transaction boundaries.
- Coordinates domain operations and required integrations.
- Ensures important changes are recorded in the audit history.

Application services should depend on clearly defined interfaces rather than provider-specific implementation details.

### 4.3 Domain layer

The domain layer contains the core rules and concepts of each module.

Examples include:

- Valid village identity and geographic values.
- Population record consistency.
- Rules for changing verification status.
- Rules for preserving source information.

Domain rules should be testable without starting the full application whenever practical.

### 4.4 Infrastructure layer

The infrastructure layer contains technical implementations such as:

- Spring Data JPA repositories.
- Selected native SQL queries.
- External API clients.
- Persistence mappings and infrastructure configuration.

Provider-specific and persistence-specific details should not unnecessarily leak into domain logic.

## 5. Proposed modules and responsibilities

These module boundaries are provisional and should be reviewed against the use cases and final ERD.

| Module | Main responsibilities |
| --- | --- |
| Villages and Search | Village identity, administrative affiliation, alternative names, browsing, filtering, sorting, and pagination |
| Population | Dated population records, population history, validation, and source-linked population information |
| History and Heritage | Historical overviews, timeline entries, landmarks, heritage items, and cultural characteristics |
| Geography and External Integration | Coordinates, nearby-place information, geographic lookups, and the external provider abstraction |
| Users and Permissions | Authentication, authorization, users, roles, and protected operations |
| Sources and Audit | Source metadata, provenance support, and audit records for important changes |

Agriculture, economic activities, and facilities may initially belong to the Villages module or a separate Community Context module. The team must decide based on implementation complexity and module cohesion.

Implemented packages (2026-11-26) under `com.qaryati`: `village`, `governorate`,
`population`, `history`, `heritage`, `economy`, `facility`, `source`, `audit`, `user`,
`geography`, `seed` (dev-only fixtures), `shared` and `config` (cross-cutting HTTP,
security, logging, caching and OpenAPI). `geography` depends on `village` only through
`VillageService` (`getVillage`, `applyCoordinates`); nothing depends on `geography`.
The population summary is a read-only native report that joins governorates and
villages; it does not write other modules' tables.

## 6. Module communication rules

Modules should communicate through explicit application services or defined interfaces.

For example, the Population module may need to confirm that a village exists. It should use an agreed interface rather than directly modifying the Villages module's internal entities.

Proposed dependency rules:

1. Controllers call application services.
2. Application services coordinate domain rules and repository interfaces.
3. Infrastructure implements persistence and external integration interfaces.
4. One module must not directly modify another module's database tables through its internal repository.
5. Cross-module workflows should have an explicit owner and documented transaction behavior.

**Open decision:** The team must finalize the allowed module dependency diagram and decide which shared interfaces or DTOs are needed.

## 7. REST API design

The API will use resource-oriented endpoints under `/api/v1/...`.

Illustrative endpoint groups include:

| Resource | Illustrative endpoint |
| --- | --- |
| Villages | `/api/v1/villages` |
| Village details | `/api/v1/villages/{id}` |
| Population history | `/api/v1/villages/{id}/population-records` |
| History | `/api/v1/villages/{id}/history` |
| Heritage | `/api/v1/villages/{id}/heritage-items` |
| Sources | `/api/v1/sources` |

These paths are examples for design discussion, not finalized API contracts.

The final API design must specify request and response DTOs, validation rules, filtering and pagination conventions, authentication requirements, HTTP status codes, and a consistent error response.

## 8. Persistence architecture

PostgreSQL is the selected relational database. Spring Data JPA / Hibernate will handle ordinary persistence operations, and Flyway will manage schema migrations.

The database design is documented in `docs/database.md`.

Persistence decisions include:

- Foreign keys and constraints for referential integrity.
- Transactions for multi-step operations that must succeed or fail together.
- Indexes for relevant search and history queries.
- Selected native SQL queries where justified.
- A documented strategy for conflicting records and source preservation.

The team must review the conceptual ERD before implementing the first production migrations.

## 9. Authentication and authorization

Phase 3 implements database-backed session authentication with BCrypt, CSRF and
opt-in account provisioning; see [authentication](authentication.md) and
[ADR-003](adr/ADR-003-session-authentication.md). The detailed business-role
permissions for unimplemented business operations remain deferred. Phase 4's
[authorization matrix](authorization.md) documents current route enforcement,
method security and explicitly proposed future permissions. The questions below
describe the broader
design baseline; the authentication mechanism and 30-minute idle session lifetime
are now implemented.

Phase 5's [Village API](villages.md) applies the requested ADMINISTRATOR-only
fallback to real village service writes pending business-policy confirmation.
It adds public core details and database-backed search/pagination while keeping
the legacy array collection. FK constraints enforce non-cascading deletion; no
new schema or cross-module repository access is introduced.

Phase 6 adds [sources, village-level provenance and transactional audits](sources-provenance-audit.md).
The village module owns links and calls source/audit service ports; source depends
on audit and audit depends on a stable user identity port, with no reverse repository
coupling. V2 adds only the association table; existing source/audit tables are
reused. [ADR-004](adr/ADR-004-transactional-provenance-auditing.md) records same-transaction
auditing, row-lock ordering, retention after target deletion and restricted metadata reads.

Phase 7 adds [population claims/review](population.md) in `com.qaryati.population`.
Population owns transactions and calls village existence, minimal source-reference,
user identity and audit service ports. No module depends back on population; no
cross-module repository access is added. V3 retains legacy evidence privately and
adds managed-review constraints/revision uniqueness. Explicit expected versions and
row locks protect edits/reviews/corrections; public DTOs exclude private workflow
fields. [ADR-005](adr/ADR-005-population-review-and-competing-evidence.md) records
provisional permissions, immutable reviewed evidence, approved-only reads and
potential disagreements without canonical winner selection.

Spring Security will protect write and administrative operations.

Public read access and protected write access are proposed in `docs/use-cases.md`, but the exact role model remains open.

Current authentication/CSRF, session lifetime and implemented operation grants are
documented in the feature guides and [handoff](team-handoff.md). The list below is
the broader design baseline: future-module permissions and team confirmation of
provisional policies remain open; authentication is already implemented.

The broader baseline asks the team to finalize:

- Authentication mechanism and credential handling.
- Exact roles and permissions.
- Who may create, edit, verify, and remove each record type.
- Whether contributors may verify their own submissions.
- Token or session lifetime, where applicable.
- CORS, rate limiting, and secret-management policies.

Passwords must not be stored in plaintext. Secrets must not be committed to Git or included in application logs.

## 10. External API integration

Qaryati must integrate at least one external geographic or mapping API.

The Geography and External Integration module will expose a provider-independent interface. The selected provider's HTTP client and response mapping will remain in the infrastructure layer.

The integration must:

- Use configured timeouts.
- Handle provider errors without crashing the application.
- Define retry behavior or justify why retries are not used.
- Respect provider rate limits.
- Use caching where beneficial.
- Validate returned information before it is accepted as village data.

**Implemented (2026-11-26, [ADR-006](adr/ADR-006-external-geocoding.md)):** OpenStreetMap
Nominatim behind the `GeocodingProvider` port; 2 s connect / 5 s read timeouts; at most
3 attempts with exponential backoff for 5xx and I/O/timeouts only; 1 request/second
limiter; 24 h Caffeine cache of successful lookups; coordinate-range and regional-bounds
validation; 503 ProblemDetail on any provider failure. Administrators review suggestions
and apply one by place ID; the provider's coordinates are written with an audit record.
The provider choice and limits remain provisional pending team confirmation.

## 11. Error handling and observability

The backend will use consistent structured API errors for validation failures, missing resources, unauthorized operations, forbidden operations, conflicts, and unexpected failures.

The implementation must define logging levels, environment-specific configuration, and request correlation or tracing.

Logs must not expose passwords, tokens, or other sensitive information.

The exact error schema and logging format will be documented with the API implementation.

**Implemented (2026-11-26):**

- Errors: RFC 9457 ProblemDetail (`type`, `title`, `status`, `detail`, `instance`,
  `requestId`, optional `errors`) from both MVC advice and security filters; documented
  in the OpenAPI `Problem` schema. 429 (rate limit) and 503 (geocoding) were added.
- Correlation: `RequestCorrelationFilter` runs first, keeps a well-formed
  `X-Request-Id` or generates a UUID, puts it in the MDC (`requestId`) and echoes it.
- Logging: `[requestId]` in the console pattern (dev/test) and ECS JSON in prod; one
  access line per request with method, path, status and duration only. Security debug,
  SQL and bind-parameter logging are pinned to non-debug levels. Tests assert that
  passwords, CSRF tokens, cookies and query values never appear in log output.

## 12. Testing strategy

Testing will cover:

- Unit tests for domain and application rules.
- Controller and API tests for validation and error responses.
- Authorization tests for protected operations.
- Persistence integration tests for relationships and transaction consistency.
- External API integration tests for timeouts, invalid responses, and provider failures.

JUnit and Spring Boot Test are selected. Testcontainers may be used for integration tests that require PostgreSQL.

Mock external providers where appropriate so tests do not depend on a live third-party service.

## 13. Performance strategy

The project must include load testing with k6 or an approved equivalent.

Required scenarios include:

- A read-heavy scenario, such as village search and village details.
- An authenticated write scenario, such as creating or updating a record.

The performance report must include average response time, p95 latency, throughput, error rate, identified bottlenecks, and measured before/after results for an evidence-based improvement.

Potential optimizations such as indexes, query changes, or caching must be justified by measurements rather than assumptions.

**Status (2026-11-26):** `perf/read-heavy.js` and `perf/write-oriented.js` implement the two
scenarios against dev-only synthetic seed data (`QARYATI_SEED_ENABLED`, ~2000 villages).
[performance.md](performance.md) is the report template; no measurements are recorded
yet. Caching of governorates and village details exists but its benefit is unmeasured.

## 14. Deployment and configuration

The application and PostgreSQL will run through Docker and Docker Compose for reproducible local startup.

Environment-specific values must be supplied through configuration rather than hard-coded into source files.

The deployment documentation must describe required environment variables, database migrations, startup steps, and how to access the API documentation.

Production hosting is outside the mandatory initial scope unless the team chooses to add it.

**Implemented (2026-11-26):** `application.yaml` holds shared settings;
`application-dev.yaml` (default), `application-test.yaml` (all tests) and
`application-prod.yaml` hold environment-specific values, each read from `QARYATI_*`
environment variables. Production requires the database settings with no defaults and
defaults to secure cookies, JSON logs, health-only actuator exposure and no Swagger UI.
CORS (exact credentialed origins) and rate limits (login per IP, writes per user) are
configurable. The README lists every variable.

## 15. Architecture Decision Records

At least three ADRs are required by the assignment. Proposed records are:

| ADR | Decision to document |
| --- | --- |
| ADR-001 | Java 21, Spring Boot, and PostgreSQL technology stack |
| ADR-002 | Modular Monolith architecture |
| ADR-003 | Database-backed session authentication (implemented in Phase 3) |
| ADR-004 | Explicit provenance and transactional auditing (implemented in Phase 6) |
| ADR-005 | Population review, revisions and competing evidence (implemented in Phase 7) |
| ADR-006 | External geocoding provider (Nominatim) and resilience strategy (implemented 2026-11-26) |

Each ADR should record the context, considered alternatives, decision, consequences, and trade-offs.

ADR-006's provider choice and limits are provisional pending team confirmation.
ADR-003 records the authentication decision separately.

## 16. Open architecture decisions

Before implementation, the team must confirm:

1. Exact Spring Boot release and project dependencies.
2. Final module boundaries and allowed dependencies.
3. Business authorization rules (session authentication is implemented in ADR-003).
4. Verification workflow and conflict-handling policy.
5. Final API and error contracts.
6. External provider and resilience settings.
7. Transaction boundaries and audit-retention rules.
8. Database constraints, indexes, and native SQL candidates.
9. Logging, configuration, and deployment details.

This document is the initial architecture baseline and must be updated when these decisions are approved.
