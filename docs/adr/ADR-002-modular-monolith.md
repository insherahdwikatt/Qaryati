
# ADR-002: Adopt a Modular Monolith Architecture

- **Status:** Accepted for the architectural style; module boundaries pending review
- **Date:** To be confirmed by the team
- **Decision makers:** Qaryati development team

## Context

Qaryati is an API-centric platform for organizing and retrieving information about Palestinian villages.

The backend must support several related areas, including village identity, search, geography, population records, history, heritage, sources, permissions, and audit history.

These areas have distinct responsibilities but also share workflows and data relationships. For example, a population record belongs to a village, and a heritage item may reference both a village and a source.

The team needs an architecture that supports separation of responsibilities, collaborative development, testing, and maintainability without introducing unnecessary deployment complexity.

## Decision

The team will implement Qaryati as a **Modular Monolith** using Spring Boot.

The system will run as one backend application and will be organized internally into modules with explicit responsibilities and controlled dependencies.

Modules will not be deployed as independent services in the initial implementation.

The application will expose versioned REST APIs under `/api/v1/...` and use PostgreSQL for relational persistence.

## Proposed module boundaries

The following modules are an initial design proposal and must be reviewed against the requirements, use cases, and database model.

| Module | Responsibilities |
| --- | --- |
| Villages and Search | Village identity, administrative affiliation, alternative names, browsing, filtering, sorting, and pagination |
| Population | Dated population records, population history, and related validation |
| History and Heritage | Historical entries, heritage items, landmarks, and cultural information |
| Geography and External Integration | Coordinates, nearby places, geographic lookups, and the external API provider abstraction |
| Users and Permissions | Authentication, authorization, users, roles, and protected operations |
| Sources and Audit | Source metadata, provenance support, and audit records |

Agriculture, economic activities, and facilities may be included in the Villages module or grouped into a separate Community Context module. This boundary remains open.

## Internal structure

Each module should separate its responsibilities into layers where appropriate:

```text
module-name/
├── api/
├── application/
├── domain/
└── infrastructure/
```

The layers have the following responsibilities:

- **API:** REST controllers, request DTOs, response DTOs, and input validation.
- **Application:** Use-case coordination, workflows, and transaction boundaries.
- **Domain:** Business concepts, rules, and invariants.
- **Infrastructure:** Persistence implementations, external API clients, and technical configuration.

The exact Java package structure may vary by module, but the separation of responsibilities should remain clear.

## Module communication

Modules should communicate through explicit application services or defined interfaces rather than depending directly on each other's internal implementation details.

For example, the Population module may need to confirm that a village exists. It should use an agreed interface instead of modifying the Villages module's internal persistence entities.

Proposed rules:

1. Controllers delegate use-case execution to application services.
2. Application services coordinate domain rules and infrastructure interfaces.
3. Infrastructure provides implementations for persistence and external integrations.
4. Modules should not directly modify another module's data through its internal repositories.
5. Cross-module workflows must have a clear owner and documented transaction behavior.

These rules are the initial design baseline. The final dependency diagram and any shared interfaces must be agreed upon before implementation.

## Alternatives considered

### Traditional layered monolith without explicit modules

A single application organized mainly by technical layers, such as controllers, services, and repositories.

This can be straightforward to start, but responsibilities for different business areas may become mixed as the application grows.

### Microservices

Separate independently deployed services for different business areas.

This can provide independent deployment and scaling, but introduces additional concerns such as network communication, distributed transactions, service discovery, and operational coordination.

### Modular Monolith — selected

A single deployed application with explicit internal module boundaries.

This approach supports separation of responsibilities while retaining a simpler initial deployment model.

The team has selected this architecture as its implementation baseline. This ADR does not claim that a formal performance benchmark of the alternatives was performed.

## Consequences

### Positive consequences

- The backend can be built, tested, and deployed as one application.
- Modules provide clear ownership of related features.
- Internal communication does not require network calls between services.
- A shared database can support related data and transactional workflows.
- Module boundaries can help team members work on separate features.

### Trade-offs and risks

- Module boundaries must be enforced through code structure and review.
- Shared database access can create unwanted coupling if ownership rules are ignored.
- Changes to common interfaces may affect multiple modules.
- The application is deployed as one unit, so modules cannot be deployed independently.
- Cross-module workflows may become difficult to maintain if dependencies are not controlled.

## Implementation guidance

1. Create a clear package structure for the agreed modules.
2. Keep controllers focused on HTTP handling.
3. Put use-case coordination in application services.
4. Keep domain rules separate from provider-specific and persistence-specific code where practical.
5. Define interfaces for external integrations.
6. Use DTOs for API requests and responses.
7. Review module dependencies during Pull Requests.
8. Add automated tests for module behavior and cross-module workflows.

## Decisions still open

This ADR does not finalize:

- The exact module dependency diagram.
- Whether agriculture, economy, and facilities need a separate module.
- Shared interfaces and DTOs between modules.
- Ownership of cross-module transactions.
- Detailed enforcement of module boundaries in the codebase.

These decisions must be reflected in `docs/architecture.md` when the team approves them.

## Related documents

- `docs/requirements.md`
- `docs/use-cases.md`
- `docs/database.md`
- `docs/architecture.md`
- `docs/adr/ADR-001-technology-stack.md`
