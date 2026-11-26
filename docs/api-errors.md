# Phase 2: validation and REST errors

Phase 7 [population APIs](population.md) reuse this ProblemDetail infrastructure.
Invalid bodies/query/preconditions are 400; hidden or missing nested records are 404;
ownership/self-review denials are 403. Known claim/successor unique conflicts,
stale expected versions and invalid transitions are 409 with constant safe details.
Only matching known constraint names and SQLSTATEs are classified; unrelated
persistence failures and required-audit failures remain 500 and roll back the write.
The endpoint summary below describes the original Phase 2 checkpoint.

The implemented business routes are `GET /api/v1/governorates` and
`GET /api/v1/villages`. They accept no declared body, path variables, or query
parameters. Both retain their existing JSON arrays, including `200 []` for empty
collections. Additional query parameters are not validated filters.

## Error contract

Shared MVC infrastructure in `com.qaryati.config.ApiExceptionHandler` extends
Spring's `ResponseEntityExceptionHandler`. Errors use RFC 9457 ProblemDetail,
`application/problem+json`, with `type`, `title`, numeric `status`, safe `detail`,
and `instance` (request path without query values). Spring retains protocol
headers such as `Allow` and `Accept`.

Phase 5 permits ADMINISTRATOR village writes. An authenticated CONTRIBUTOR or
VERIFIER with valid CSRF is still blocked on POST `/api/v1/villages`, returning:

```json
{
  "type": "about:blank",
  "title": "Forbidden",
  "status": 403,
  "detail": "Access denied or CSRF token missing or invalid.",
  "instance": "/api/v1/villages"
}
```

MVC infrastructure covers body and method input validation (400), malformed JSON,
missing required parameters and type conversion failures (400), unknown routes
(404), unsupported methods (405), unacceptable response media (406), oversized
requests (413), unsupported request media (415), and unexpected failures (500).
These MVC responses require a request to pass authorization first. The 404 and
405 handlers and protocol headers remain tested through explicitly admitted
test-only routes; unmatched production paths/methods now stop at security.
Unexpected failures are logged at ERROR using SLF4J. Client responses exclude
exception messages, stack traces, rejected values, SQL, and internal class names.
Unclassified persistence exceptions remain 500. Phase 6 extends identified FK
conflicts to the ninth village dependency and four source references, and handles
the association pair's actual unique constraint. Missing village/source/governorate
references are 404. Only constant safe conflict descriptions are returned; SQLSTATE
and exact key names are checked inside the service. See [Village API](villages.md)
and [Sources/provenance/audit](sources-provenance-audit.md). Return-value validation failures remain
server errors, rather than blaming the client.

Validation failures additionally contain `errors`, an array of `{field, message}`.
Standard constraint codes map to stable messages without interpolating rejected
values; unknown constraints use `Invalid value.`. Object/cross-parameter errors
use `request`. Example from the **test-only** controller (not a deployed route):

```json
{
  "type": "about:blank",
  "title": "Bad Request",
  "status": 400,
  "detail": "Request validation failed.",
  "instance": "/test-input",
  "errors": [{"field": "name", "message": "Must not be blank."}]
}
```

## Security boundary

Phase 3 now provides database-backed sessions, a public CSRF-token endpoint and
filter-chain ProblemDetail responses; see [authentication](authentication.md).
The two collection GETs remain public, and CSRF protection remains enabled.
Protected anonymous reads return 401; unsafe requests without valid CSRF return
403 before MVC. Dedicated security handlers write the same error contract;
controller advice does not replace filter-chain handlers. HTTP Basic has been
replaced by session login.
Phase 4 further denies unmatched paths/methods for authenticated users too (403).
Exact authenticated profile/health/info reads remain available. Phase 5 explicitly
adds public village details/search and ADMINISTRATOR village writes. See
[authorization](authorization.md) for the allowlist and current policy matrix.

## Automated tests

Use Java 21 and the Maven Wrapper. In PowerShell:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21' # adjust to your Java 21 installation
.\mvnw.cmd '-Dtest=ApiExceptionHandlerTest' test
```

This MVC slice uses mocked services, the production security chain and a separate
test-only chain admitting three literal infrastructure-test paths. It does not
start a database or write data. It verifies real empty and
populated collection responses, error statuses and fields, sanitization, protocol
headers, and authentication/CSRF preservation. Validation, JSON and parameter
cases demonstrate infrastructure readiness, not implemented business writes.

For the complete suite, start Docker Desktop and use Java 21:

```powershell
.\mvnw.cmd test
```

The original repository tests read using `findAll()` and, as of Phase 6, also use
disposable PostgreSQL so no tests need development credentials or apply migrations
there. Full application tests still run Flyway and Hibernate schema validation
inside Testcontainers. Do not reset development or remove volumes. At runtime,
Docker connects at `postgres:5432`; host execution connects at
`localhost:5433`. `application.yaml` defaults to host port 5432, so set the URL
explicitly for this Compose setup. Required configuration names are
`QARYATI_DB_URL`, `QARYATI_DB_USERNAME`, `QARYATI_DB_PASSWORD`. Compose supplies
the internal URL/username through `SPRING_DATASOURCE_URL` and
`SPRING_DATASOURCE_USERNAME`.

Verification on 2026-10-17 with Java 21.0.6:

- `.\mvnw.cmd -o '-Dtest=ApiExceptionHandlerTest' test`: 16 tests, no failures,
  errors or skips.
- `.\mvnw.cmd -o test`: 19 tests (16 MVC + 3 existing), no failures, errors or
  skips. PostgreSQL used host port 5433 and the existing container credential,
  read into the process environment without displaying it. Flyway validated the
  existing migration and reported no migration necessary.
- Initial sandbox runs stalled on Mockito JVM attachment pipe access. The first
  unrestricted full run exposed a missing explicit problem type (fixed) and two
  database-context errors due to an absent host password (resolved using the
  running container environment). The final commands above both passed.
- Apidog/manual HTTP checks were not executed, and the running application was
  not rebuilt or deployed automatically.

## Apidog checks

1. After rebuilding locally with `docker compose up -d --build`, set an Apidog
   environment variable `baseUrl` to `http://localhost:8080`.
2. Send `GET {{baseUrl}}/api/v1/governorates`, with no authentication and
   `Accept: application/json`. Expect 200 and an array (`[]` if the database is empty).
3. Send the same GET for `/api/v1/villages`. Expect 200 and a page object (since
   2026-11-26 the collection is paginated; see [Village API](villages.md)). Stored data
   can make either response nonempty; do not delete records to reproduce an empty result.
4. Send `GET /api/v1/villages` with `Accept: application/xml`. Expect 406 with
   ProblemDetail, status 406 and instance `/api/v1/villages` (the framework can
   fall back to a problem media type for errors).
5. Send `GET /api/v1/unknown` anonymously. Expect 401 from security; do not expect
   the MVC handler to run. Phase 3 formats this 401 as ProblemDetail too. With a
   valid authenticated session, Phase 4 now denies the same request with 403.
6. Send `POST /api/v1/villages` without CSRF. Expect 403 from security. With a
   valid CONTRIBUTOR/VERIFIER session and token, it still returns 403 from role
   authorization. Phase 5 ADMINISTRATOR sessions can create with valid JSON (201),
   or receive request validation errors (400). Protocol-level 405/Allow behavior
   remains covered on test-only paths. Follow token retrieval and login in
   [authentication](authentication.md) and request bodies in [Village API](villages.md).

Do not invent credentials or disable security to run optional checks. Phase 5's
real village endpoints now exercise body validation and parameter conversion;
the test-only routes still provide focused framework regression coverage.
Do not induce database failures on the development database to reproduce a 500.

## Requirements and limits

| Source | Phase 2 evidence |
| --- | --- |
| `docs/requirements.md`, API-01 | Consistent structured errors and appropriate statuses; validation infrastructure and documented API checks. Filtering/pagination and full API documentation remain deferred. |
| `docs/requirements.md`, NFR-01; `docs/adr/ADR-002-modular-monolith.md` | Shared HTTP advice in config, without new dependencies between domain modules or business logic in controllers. |
| `docs/requirements.md`, NFR-02 | Environment-based setup and sanitized client errors; existing security retained. Full observability/security requirements remain deferred. |
| `docs/requirements.md`, NFR-03 | MVC behavior tests with mocked services; existing read-only persistence tests retained. |
| `docs/architecture.md`, sections 4.1, 11, 12; ADR-001 implementation guidance | Central error contract and controller/validation tests using existing framework dependencies. |

The original instructor specification/grading rubric is not present; the working
baseline attributes requirements to it, but full instructor compliance cannot be
independently verified.

Phase 5 implements validated village write DTOs. Future other-module write APIs
must add `@Valid` request DTOs with constraints derived from
approved rules and the schema (nonblank Arabic names; optional latitude -90..90,
longitude -180..180; positive land area). Optional governorate relationships must
remain optional unless requirements change. Services retain business checks such
as referenced-resource existence and accurately classified conflicts. For Spring
MVC's built-in method validation, constraints on parameters do not need class-level
`@Validated`; service proxy validation is a separate mechanism and server failures
must not automatically become client errors.

Phase 3 implements authentication and local provisioning. User administration,
broader business authorization design,
population/source/audit features, external integration, search, performance work,
and full API tooling remain deferred. Phase 2 changed no applied migration,
successful endpoint contract or security setting and required no new ADR; the
subsequent authentication decision is recorded separately in ADR-003.
