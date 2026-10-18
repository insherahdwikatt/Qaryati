# Qaryati — Software Requirements Specification

**Course:** Advanced Software Engineering, Fall 2026  
**Status:** Initial baseline for team review  
**Basis:** *Qaryati – Palestinian Villages Knowledge Platform*, course assignment  
**Technology decision:** Java 21, Spring Boot, PostgreSQL; Modular Monolith with layered modules.

## 1. Purpose and scope

Qaryati is an API-centric backend for structured, reliable information about Palestinian villages. Village records include identity and names, geography, dated population records, history and heritage, agriculture and local economy, public facilities, sources, and change history. The primary objective is to demonstrate the complete software engineering lifecycle, not maximize the feature count. A frontend is outside the mandatory scope.

The sections below distinguish **assignment requirements** from **team-selected implementation decisions** and **optional features**.

## 2. Functional requirements (assignment)

### FR-01 — Village identity and administration
- Maintain a structured village record with the current/commonly used name and English representation when available.
- Support alternative spellings, transliterations, former names, and historical names where applicable.
- Record the documented meaning or origin of the name when available.
- Represent governorate and relevant local/municipal affiliation.
- Support village search, filtering, sorting, and pagination.

### FR-02 — Geography and location
- Store geographic coordinates and a structured location description.
- Represent nearby villages/cities and relevant geographic relationships.
- Record elevation or land area when reliable information is available.

### FR-03 — Population history
- Store population as dated historical records rather than a single permanent value.
- Each record includes population value, reference year/date, and source/reference.
- Provide an API to retrieve population history for a village.
- Define validation and consistency rules for record creation and updates.

### FR-04 — History, heritage, and landmarks
- Store a historical overview and selected events/timeline entries.
- Represent applicable heritage sites and landmarks, including archaeological sites, traditional buildings, springs, religious sites, and viewpoints.
- Support documented cultural characteristics such as crafts, foods, and agricultural practices.
- Associate historical information with source metadata where applicable.

### FR-05 — Agriculture, economy, and community context
- Represent major crops, agricultural products, crafts, industries, and economic characteristics.
- Represent selected public facilities such as schools, clinics, libraries, community centers, parks, and sports facilities.
- Keep facility information as context; a municipal complaint/service-management system is outside scope.

### FR-06 — External API integration
- Integrate at least one external API improving village information (e.g., geocoding or mapping).
- Handle timeouts and provider failures without crashing the system.
- Define retry behavior or justify not retrying; respect rate limits and cache where useful.
- Isolate provider-specific implementation behind a replaceable abstraction.

### FR-07 — Provenance, permissions, and audit
- Link important population and historical information to sources/origins.
- Define who may create, edit, verify, or remove each relevant type of information.
- Audit important modifications, including actor and timestamp.
- Define a strategy for incomplete or conflicting information; do not silently overwrite evidence.
- Implement authentication and authorization for protected operations.

## 3. API and persistence requirements (assignment)

### API-01 — REST interface
- Expose versioned RESTful endpoints, e.g., `/api/v1/...`.
- Use resource-oriented URIs, appropriate HTTP methods/status codes, and consistent naming.
- Validate requests; return useful validation errors and a consistent structured error format.
- Provide filtering, sorting, and pagination on relevant list endpoints.
- Document all endpoints using API-Dog or an agreed equivalent, including authentication flow, request/response schemas, and error formats.

### DATA-01 — Relational data
- Use a relational database and ORM; demonstrate selected appropriate native/raw SQL cases.
- Produce an ERD and document important modeling decisions.
- Define transaction boundaries, multi-step consistency rules, indexing, and query-optimization decisions.

## 4. Engineering and quality requirements (assignment)

### NFR-01 — Architecture and maintainability
- Select and justify an architecture; no specific style is mandatory.
- Define cohesive modules, clear responsibilities, controlled coupling, and intentional dependency direction.
- Keep domain rules testable and independent of unnecessary infrastructure concerns.
- Avoid duplicated logic, hard-coded configuration, unnecessary global state, and tightly coupled infrastructure.

### NFR-02 — Security and operations
- Document password handling, token lifetime where applicable, CORS, rate limiting, and secret management.
- Keep secrets out of Git and sensitive information out of logs.
- Define logging levels/structure, request correlation or tracing, and environment-specific configuration.
- Use Docker for consistent startup of the application and required infrastructure.

### NFR-03 — Testing
- Define unit/integration test responsibilities, test-data strategy, and mocking decisions.
- Verify business rules, validation, authorization, persistence consistency, and external API failure handling.

### NFR-04 — Mandatory performance analysis
- Use k6 or an approved equivalent load-testing tool.
- Test a read-heavy scenario (e.g., village search/details) and an authenticated write scenario (create/update).
- Report average response time, p95 latency, throughput, error rate, and identified bottlenecks.
- Explain observed limitation, likely root cause, evidence-based optimization, and before/after results.

## 5. Process and documentation (assignment)

- Every team member contributes traceable work using feature branches and Pull Requests into `main`.
- Use meaningful, focused commits; describe changes, tests, and important decisions in PRs.
- Keep the repository clean and do not commit sensitive data.
- Document system overview/scope, architecture diagram and boundaries, ERD, API conventions/error model, authentication/authorization, external integration, performance analysis, and deployment/configuration.
- Write **at least three short Architecture Decision Records (ADRs)** explaining decisions and trade-offs.
- **Assignment deadline:** 01/12/2026.

## 6. Team-approved implementation choices (not mandated products)

| Area | Decision |
| --- | --- |
| Backend | Java 21 LTS + Spring Boot (pin a compatible release) |
| Build | Maven + Maven Wrapper |
| Database | PostgreSQL |
| Persistence | Spring Data JPA / Hibernate + selected raw SQL |
| Migrations | Flyway |
| Security | Spring Security sessions (Phase 3, ADR-003); business-role permissions deferred to Phase 4 |
| API documentation | OpenAPI / Swagger UI as an agreed equivalent, subject to any required course approval |
| Tests | JUnit + Spring Boot Test; Testcontainers where useful |
| Load testing | k6 |
| Runtime | Docker + Docker Compose |
| Collaboration | GitHub feature branches + Pull Requests |
| Architecture | Modular Monolith with layered organization inside each module |

**Provisional modules:** Villages & Search; Population; History & Heritage; Geography & External Integration; Users & Permissions; Sources & Audit. Final boundaries depend on the use cases and ERD.

## 7. Open design decisions

The team must still define and justify exact user roles and verification workflow; conflict/incomplete-data policy; endpoint/DTO/error contracts; authentication and token/session lifecycle; external API provider and resilience settings; module dependencies; transaction boundaries; indexes and caching; logging and testing strategy; and deployment configuration. Do not treat these as finalized requirements until documented.

## 8. Optional scope

A frontend, cloud deployment, and extra features may be considered after mandatory functionality, documentation, tests, and performance evidence are covered.

## 9. Verification checklist

| Requirement area | Evidence to produce |
| --- | --- |
| Village and related information | API tests and representative stored records |
| Sources, permissions, audit | Source-linked records, authorization tests, audit evidence |
| External integration | Timeout/failure tests and documented provider policies |
| Persistence | ERD, migrations, ORM and selected raw SQL examples |
| REST API | Versioned endpoints, validation/error tests, API documentation |
| Architecture | Diagram, boundaries, at least three ADRs |
| Deployment | Reproducible Docker startup instructions |
| Performance | Read/write scenarios, metrics, bottleneck analysis, before/after comparison |
| Team process | Feature branches, focused commits, reviewed PRs |

**Source:** *Qaryati – Palestinian Villages Knowledge Platform*, Advanced Software Engineering Course Project, Fall 2026, Dr. Amjad AbuHassan. This document organizes the assignment into a working baseline; the original specification remains authoritative.
