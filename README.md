# Qaryati

Qaryati is an API-centric platform for organizing and providing reliable information about Palestinian villages.

## Project Scope

The platform manages village identity, geography, population, history,
heritage, economic activities, public facilities, and their sources.

The project also includes authentication, authorization, review workflows,
audit records, and an external geocoding integration (OpenStreetMap Nominatim).

## Team

- Insherah
- Raya
- Meera
- Masuod

## Technology Stack

- Java 21
- Spring Boot 4.1.1
- Maven and Maven Wrapper
- PostgreSQL 17
- Spring Data JPA / Hibernate
- Flyway
- Spring Security
- Docker and Docker Compose
- JUnit and Testcontainers
- REST API with springdoc-openapi (Swagger UI)
- Spring Cache with Caffeine
- k6 for load testing

## Project Status

Implemented backend functionality includes:

- Governorate and village APIs, including village search and protected management.
- Alternative village names, included in village search.
- Directed village-neighbor relationships.
- Source management and village-source citations.
- Source-backed population records with review and correction workflows.
- History entries with administrator review.
- Heritage items with optional geographic coordinates and administrator review.
- Economic activities, including agriculture, with administrator review.
- Public facilities with optional geographic coordinates and administrator review.
- Database-backed session authentication and CSRF protection.
- Explicit route authorization and method-level permission checks.
- Audit records for supported changes and review decisions.
- Flyway database migrations through V8.
- Docker Compose setup for Spring Boot and PostgreSQL.
- Paginated and sortable village collection.
- Native SQL queries: name suggestions across primary and alternative names,
  and a governorate population summary.
- `dev`, `test` and `prod` profiles with environment-based configuration.
- Request correlation IDs (`X-Request-Id`), structured logging, and logs that
  exclude passwords, tokens, cookies and query strings.
- Configurable CORS and rate limiting for login and write requests (429 ProblemDetail).
- Caffeine caching for governorates and village details.
- External geocoding (OpenStreetMap Nominatim) with timeouts, limited retry,
  rate limiting, caching and audited administrator apply (ADR-006).
- OpenAPI description and Swagger UI documenting the session/CSRF flow and errors.
- Development-only synthetic seed data and k6 load-test scripts.

Verification on 2026-10-25:

- 305 automated tests passed.
- Zero failures, errors, or skipped tests.
- Docker application startup succeeded.
- Existing local database migrated successfully from V3 through V7.
- The public village collection responded successfully.

Verification on 2026-11-26: 363 automated tests passed with zero failures,
errors, or skips (`.\mvnw.cmd test`, Java 21, Docker Desktop).

The [performance report](docs/performance.md) records k6 runs on 2026-11-26:
about 100 read requests/s and 9.7 write requests/s with zero reported errors.
Suggest p95 fell from 19.26 to 8.42 ms; the back-to-back comparison was 32.25
to 8.42 ms. These synthetic laptop runs include think time, host drift and query
plan caveats; they are not capacity estimates. Raw exports are Git-ignored and
were unavailable during this documentation review; results were not reproduced.

Previous verification on 2026-11-29 recorded a successful package run with
**379 tests**, zero failures/errors/skips, and JAR creation. See the
[starter-data verification record](docs/starter-data.md). This was a previous run,
not a newly executed check. Test counts are not a completion percentage.
## Intelligent Village Data Quality Engine

An automated analytics engine that evaluates village data
coverage across six dimensions using approved evidence.

Key features:

- Explainable data coverage scoring.
- Automatic identification of missing evidence.
- Administrative dashboard for prioritizing data collection.
- Cross-module analytics using optimized SQL aggregation.
- Public and administrator-specific REST APIs.
- Integration with the existing evidence review workflow.

See [Data Quality Engine Documentation](docs/data-quality.md)
for architecture, algorithm, API endpoints, and limitations.

## Smart Village Recommendation, Comparison & Analytics Engines

Read-only, explainable analytics built directly over Qaryati's approved workflow-managed village evidence:

- **Smart Village Recommendation Engine (`GET /api/v1/villages/{villageId}/recommendations?limit=5`):** Deterministic content-based similarity across 7 Strategy Pattern dimensions (Haversine geographic distance, normalized Jaccard overlap for economy/heritage/history/facilities, comparable population scale under a conservative comparison-context policy, and land area) with dynamic weight re-normalization, minimum evidence thresholds, human-readable explanations, and the `"قرى مشابهة"` frontend section. See [Recommendations Documentation](docs/recommendations.md) and [ADR-007](docs/adr/ADR-007-content-based-recommendation-engine.md).
- **Smart Village Comparison (`GET /api/v1/villages/compare?ids=1,2,3`):** Side-by-side comparison of 2 to 4 visible villages reusing `DataQualityCalculator`, preserving competing approved population claims and comparison contexts without silently picking canonical values, and returning pairwise distances, indicative population density (explicitly flagged as unverified for geographic boundary and time-period alignment), same-context population growth, and shared traits. Integrated as a dedicated Arabic comparison view (`مقارنة القرى`). See [Village Comparison Documentation](docs/village-comparison.md) and [ADR-008](docs/adr/ADR-008-village-comparison-and-competing-evidence.md).
- **Historical Village Timeline (`GET /api/v1/villages/{villageId}/timeline`) & Geographic Neighbor Suggestions (`GET /api/v1/villages/{villageId}/neighbors/suggestions`):** Chronological view of explicitly dated approved history and population records without fabricated dates, plus read-only coordinate-based nearby village suggestions explicitly distinguished from officially documented neighbor records. See [Timeline & Neighbor Suggestions Documentation](docs/timeline-and-neighbor-suggestions.md).
## API Overview

All application API paths below use the `/api/v1` prefix.

### Villages

- Governorates: `/api/v1/governorates`
- Village collection: `/api/v1/villages`
- Village search: `/api/v1/villages/search`
- Village name suggestions: `/api/v1/villages/suggest?q=...` (primary and alternative names)
- Village details: `/api/v1/villages/{id}`
- Village data coverage: `/api/v1/villages/{id}/data-quality` (administrator report: `/api/v1/admin/data-quality/report`)
- Similar village recommendations: `/api/v1/villages/{id}/recommendations?limit=5`
- Multi-village comparison (2–4 villages): `/api/v1/villages/compare?ids=1,2,3`
- Chronological village timeline: `/api/v1/villages/{id}/timeline`
- Geographic neighbor suggestions (read-only): `/api/v1/villages/{id}/neighbors/suggestions`
- Governorate population summary: `/api/v1/population-summaries/governorates`
- Geocoding suggestions (administrator): `GET /api/v1/villages/{id}/geocode`
- Apply a suggestion (administrator): `POST /api/v1/villages/{id}/geocode/apply`

Village reading is public. Village creation, replacement, and deletion
require an administrator. Deletion is blocked when dependent records exist.

The village collection is paginated and sortable (`page`, `size`, `sort`, `direction`)
and returns the same page envelope as `/search`. An empty database returns an empty `content` array.

Geocoding returns OpenStreetMap suggestions only; nothing changes until an
administrator applies one by `placeId`. The provider's coordinates are then stored
with an audit record naming the provider and place. If the provider is unavailable
the endpoint returns 503 and the rest of the API is unaffected. See
[ADR-006](docs/adr/ADR-006-external-geocoding.md).

Interactive documentation: http://localhost:8080/swagger-ui.html (OpenAPI JSON at
`/v3/api-docs`). It explains the CSRF → login → session-cookie flow and the
error format. It is disabled in the `prod` profile unless `QARYATI_API_DOCS_ENABLED=true`.

### Alternative Names

Base path:

`/api/v1/villages/{villageId}/names`

- GET lists names publicly.
- POST creates a name and requires an administrator.
- PUT `/{id}` replaces a name and requires an administrator.
- DELETE `/{id}` deletes a name and requires an administrator.

Village search matches alternative names as well as the primary village
names without duplicating village results.

### Neighbor Relationships

Base path:

`/api/v1/villages/{villageId}/neighbors`

- GET lists neighbors publicly.
- PUT `/{neighborVillageId}` creates or updates a directed relationship
  and requires an administrator.
- DELETE `/{neighborVillageId}` removes a relationship and requires
  an administrator.

Self-links are rejected. A relationship from A to B does not automatically
create a relationship from B to A. Linked villages are protected from deletion.

### Sources and Population Records

Source management and village-source citations are documented in
[Sources, provenance and auditing](docs/sources-provenance-audit.md).

Population records support dated source-backed claims, review, correction
revisions, and competing-source alternatives. Their permissions and workflow
differ from the content modules below. See
[Population API](docs/population.md).

### Reviewed Content

| Module | Base path |
| --- | --- |
| History | `/api/v1/villages/{villageId}/history-entries` |
| Heritage | `/api/v1/villages/{villageId}/heritage-items` |
| Economy and agriculture | `/api/v1/villages/{villageId}/economic-activities` |
| Public facilities | `/api/v1/villages/{villageId}/facilities` |

Each module supports:

| Method | Path relative to base | Purpose |
| --- | --- | --- |
| GET | Base path | Search, filter, sort, and paginate |
| GET | `/{id}` | Read one visible record |
| POST | Base path | Submit a pending record |
| PUT | `/{id}` | Replace the author's pending submission |
| POST | `/{id}/review` | Administrator approval or rejection |

Review policy:

- Any authenticated, persisted user can submit a record.
- New submissions require a source and start as `PENDING`.
- Anonymous readers see only approved, workflow-managed records.
- Authors can also see their own pending and rejected submissions.
- Administrators can inspect all records, including legacy records.
- Only the author can edit their pending submission.
- Only administrators can approve or reject submissions.
- Administrators cannot review their own submissions.
- Rejection requires a nonblank reason.
- Updates and reviews require `expectedVersion`.
- Stale versions produce a conflict response.
- Reviewed records cannot be edited or reviewed again.
- These modules do not expose deletion endpoints.
- Public responses hide author and review metadata.
- Legacy records remain outside the review workflow and are not
  automatically approved or made public.
- Creation, meaningful updates, and review decisions create audit records.

Heritage and facility coordinates are optional. When provided, latitude and
longitude must both be present and within their allowed ranges.

Update request payloads contain `expectedVersion` and the module-specific
data property:

| Module | Data property |
| --- | --- |
| History | `entry` |
| Heritage | `item` |
| Economy | `activity` |
| Facilities | `facility` |

Review requests contain `expectedVersion`, `decision` (`APPROVE` or `REJECT`),
and an optional `reason` that becomes required for rejection.

Write requests require session authentication and a valid CSRF token.

## Getting Started with Docker

### Prerequisites

- Git
- Docker Desktop, running
- Windows PowerShell for the commands below

### Get the Code

For a new checkout:

```powershell
git clone https://github.com/insherahdwikatt/Qaryati.git
cd Qaryati
```

For an existing checkout, check the working tree before updating:

```powershell
git status
git fetch origin
```

When the working tree is clean and you intend to bring the current branch
up to date with `main`:

```powershell
git merge --ff-only origin/main
```

If the fast-forward fails, inspect the branch differences before proceeding.

### Set the Local Database Password

Set `QARYATI_DB_PASSWORD` in the same PowerShell window used to start Compose.
The following prompts without displaying the password:

```powershell
$dbSecret = Read-Host "Database password" -AsSecureString
$env:QARYATI_DB_PASSWORD = [System.Net.NetworkCredential]::new("", $dbSecret).Password
Remove-Variable dbSecret
```

For an existing database volume, use its existing database password.
Changing this environment variable does not change the PostgreSQL user's
stored password.

The environment variable applies to the current PowerShell session.
Set it again when using a new session.

Never print, share, or commit database passwords.

### Build and Start

```powershell
docker compose up -d --build
```

This builds the current application code and starts the application and
database. Flyway applies pending migrations during application startup.

### Check Startup

```powershell
docker compose ps
```

Check application startup and migration messages:

```powershell
docker compose logs --tail=100 app
```

Confirm successful application startup as well as running containers.

### Access the API

Open:

http://localhost:8080/api/v1/villages

A page with an empty `content` array means the village collection is empty.

### Services

| Service | Local address |
| --- | --- |
| Spring Boot API | `localhost:8080` |
| PostgreSQL | `localhost:5433` |

### Stop and Resume

Stop the project while preserving its containers and database data:

```powershell
docker compose stop
```

Resume the existing containers:

```powershell
docker compose start
```

After changing application code, rebuild with:

```powershell
docker compose up -d --build
```

### Data and Secrets

- Database data is stored in a persistent Docker volume.
- Preserve database volumes when stopping or rebuilding the project.
- Never commit `.env` files containing secrets or database passwords.
- Do not delete database volumes to clean up tests or demonstrations.

## Configuration and Profiles

| Profile | Used for | Notes |
| --- | --- | --- |
| `dev` (default) | Local development and Compose | Database defaults to `localhost:5433` (Compose host port); CORS allows `localhost:3000` and `localhost:5173`; DEBUG logs for `com.qaryati` |
| `test` | Automated tests (activated by `src/test/resources`) | Testcontainers database only; caching and rate limiting off (re-enabled in their own tests); geocoding never reaches the internet |
| `prod` | Deployments | Database URL, username and password are required; secure-cookie default true (Compose overrides it unless explicitly set); JSON (ECS) logs; Swagger UI off |

Select a profile with `SPRING_PROFILES_ACTIVE` (Compose passes it, default `dev`).
All environment-specific settings are environment variables; none hold secrets in Git.

| Variable | Default | Purpose |
| --- | --- | --- |
| `QARYATI_DB_URL`, `QARYATI_DB_USERNAME`, `QARYATI_DB_PASSWORD` | dev: `jdbc:postgresql://localhost:5433/qaryati`, `qaryati`, none | Database connection (required in `prod`) |
| `QARYATI_SESSION_TIMEOUT`, `QARYATI_SESSION_COOKIE_SECURE` | `30m`, `false` (`true` in prod) | Session lifetime and Secure cookie flag |
| `QARYATI_CORS_ALLOWED_ORIGINS` | none (dev: localhost:3000, 5173) | Comma-separated exact origins for credentialed browser calls |
| `QARYATI_RATE_LIMIT_ENABLED` | `true` | Turn rate limiting on/off |
| `QARYATI_RATE_LIMIT_LOGIN_CAPACITY` / `_PERIOD` | `10` / `1m` | Login attempts per client IP |
| `QARYATI_RATE_LIMIT_WRITE_CAPACITY` / `_PERIOD` | `60` / `1m` | POST/PUT/DELETE per user (or IP when anonymous) |
| `QARYATI_CACHE_TYPE`, `QARYATI_CACHE_SPEC` | `caffeine`, `maximumSize=5000,expireAfterWrite=10m` | Spring Cache provider and Caffeine spec |
| `QARYATI_GEOCODING_ENABLED`, `QARYATI_GEOCODING_USER_AGENT`, `QARYATI_GEOCODING_CONTACT_EMAIL` | `true`, `Qaryati-geocoder/0.1`, none | Nominatim access; add operator contact details per its usage policy |
| `QARYATI_GEOCODING_CONNECT_TIMEOUT`, `_READ_TIMEOUT`, `_MAX_ATTEMPTS` | `2s`, `5s`, `3` | Geocoding resilience settings (see ADR-006) |
| `QARYATI_API_DOCS_ENABLED` | `true` (`false` in prod) | Swagger UI and `/v3/api-docs` |
| `QARYATI_LOG_LEVEL`, `QARYATI_LOG_FORMAT` | dev `DEBUG` / prod `INFO`; prod `ecs` | Application log level; structured format in prod |
| `QARYATI_SEED_ENABLED`, `QARYATI_SEED_VILLAGE_COUNT` | `false`, `2000` | Synthetic load-test data, `dev` profile only |

Every response carries an `X-Request-Id` header (a well-formed client value is kept,
otherwise one is generated). The same ID appears in every log line for that request
and in error responses as `requestId`. Logs never include passwords, CSRF tokens,
cookies, request bodies or query strings.

Rate-limited requests return `429 Too Many Requests` as a ProblemDetail with a
`Retry-After` header. Limits are held in memory per application instance.

## Authentication and Authorization

The application uses database-backed session authentication.

See [Authentication](docs/authentication.md) for local account provisioning,
login, CSRF tokens, session cookies, logout, and limitations.

See [Authorization](docs/authorization.md) for the earlier permissions
matrix and [API errors and validation](docs/api-errors.md) for error handling.

New reviewed-content permissions are summarized above and enforced in
the current security configuration and services. Unmatched routes are denied.

## Database Migrations

| Version | Purpose |
| --- | --- |
| V1 | Initial schema (`V1__initial_schema.sql`) |
| V2 | Village-source association table (`V2__village_sources.sql`) |
| V3 | Population workflow and legacy handling (`V3__population_review.sql`) |
| V4 | History review workflow (`V4__history_review.sql`) |
| V5 | Heritage review workflow (`V5__heritage_review.sql`) |
| V6 | Economic activity sources and review (`V6__economic_activity_review.sql`) |
| V7 | Facility sources and review (`V7__facility_review.sql`) |
| V8 | Village-name trigram indexes (`V8__village_name_trigram_indexes.sql`) |

Applied migration files must not be edited. Add a new migration for later
schema changes.

## Running Tests

Java 21 and a running Docker engine are required for the PostgreSQL
Testcontainers integration tests.

Run all tests:

```powershell
.\mvnw.cmd test
```

Compile application code:

```powershell
.\mvnw.cmd compile
```

Run a specific test class, for example:

```powershell
.\mvnw.cmd "-Dtest=FacilityApiTest" test
```

Integration tests use disposable PostgreSQL containers rather than the
development database managed by Compose.

The verification run on 2026-10-25 passed all 305 tests, including repository
and API coverage for names, neighbors, history, heritage, economy, and facilities.

## Feature Branch Workflow

Work on your assigned branch and keep commits focused on one feature.

Before committing:

```powershell
git status --short
```

Stage the intended files explicitly, then check the staged changes:

```powershell
git diff --cached
git diff --cached --check
```

Commit, push your branch, and open a pull request targeting `main`.
Review the changes and applicable checks before merging.

After merging, synchronize your clean feature branch:

```powershell
git fetch origin
git merge --ff-only origin/main
git push origin YOUR_BRANCH
```

Replace `YOUR_BRANCH` with your actual branch name.

## Documentation

For a small **real curated Palestinian village dataset**, separate from synthetic
performance fixtures, see [Starter data](docs/starter-data.md). It includes an
explicit local Docker import command, verified references, safe reruns and the
existing separate-reviewer workflow. It is never imported on normal app startup.

After the guide's environment and existing-administrator prerequisites, run:

```powershell
docker compose -f compose.yaml -f compose.starter.yaml --profile starter run --build --rm starter
```

Imported reviewable claims start `PENDING`. Another eligible local account must
review them; local approvals are not distributed through Git. Coordinates and
several optional fields remain null; starter data is not complete module content.
Synthetic `SEED-` performance fixtures are separate from curated real facts.

- [API errors and validation](docs/api-errors.md)
- [Authentication](docs/authentication.md)
- [Authorization](docs/authorization.md)
- [Village API](docs/villages.md)
- [Sources, provenance and auditing](docs/sources-provenance-audit.md)
- [Population API](docs/population.md)
- [Architecture](docs/architecture.md) and [database design and ERD](docs/database.md)
- [Performance testing report](docs/performance.md) and [k6 scripts](perf/README.md)
- [ADR-006: External geocoding](docs/adr/ADR-006-external-geocoding.md)
- [ADR-007: Content-based recommendation engine](docs/adr/ADR-007-content-based-recommendation-engine.md)
- [ADR-008: Multi-village comparison preserving competing evidence](docs/adr/ADR-008-village-comparison-and-competing-evidence.md)
- [Data Quality Engine](docs/data-quality.md)
- [Smart Village Recommendation Engine](docs/recommendations.md)
- [Smart Village Comparison](docs/village-comparison.md)
- [Historical Timeline & Geographic Neighbor Suggestions](docs/timeline-and-neighbor-suggestions.md)
- [Team handoff](docs/team-handoff.md)
- [Curated starter data and import](docs/starter-data.md)

Some linked guides describe earlier milestones and may not yet cover the
new content modules. Use this README alongside the current controllers,
request/response classes, migrations, and tests.


## Final Project Status

The core project requirements have been implemented,
including:

- Modular monolith architecture and layered components.
- Versioned RESTful APIs.
- PostgreSQL, JPA, native SQL and Flyway migrations.
- Authentication, authorization and public registration.
- Source provenance, review workflows and audit history.
- External geocoding integration with resilience mechanisms.
- Caching, rate limiting and request correlation.
- Docker-based deployment.
- OpenAPI documentation.
- Performance testing and evidence-based optimization.
- Architecture documentation, ERD and six ADRs.

Additional implemented features include a responsive
Arabic frontend and a reusable village data importer.

### Final Verification

Completed on 2026-11-30:

- All 385 automated backend tests passed.
- Zero failures, errors or skipped tests.
- Frontend production build succeeded.
- Docker build and application startup succeeded.
- Registration API and security tests passed.
- Registration OpenAPI documentation was reviewed.
- Fresh-database import completed successfully.
- Repeat import created no duplicate records.

### Known Limitations and Future Improvements

- Expand the curated dataset with additional reliable
  village information and source references.
- Newly imported evidence requires independent review.
- Retain raw performance testing results for future
  reproducibility.
- Extend performance testing to larger datasets.
- Continue expanding API examples and documentation.
- Support immediate session-authority refresh and
  multi-instance session management if required.
- For HTTPS deployment, explicitly enable secure session
  cookies using QARYATI_SESSION_COOKIE_SECURE=true.

These limitations and future improvements do not prevent
the current system from operating within its implemented
scope.




## Frontend Application

Qaryati includes a responsive Arabic RTL frontend built
with React and Vite.

### Features

- Village browsing, searching and governorate filtering.
- Detailed village profiles and information categories.
- User registration, login and logout.
- Administrator village management.
- Data approval and rejection workflows.
- Population and village statistics.
- Source and reference display.

### Running the Frontend

Requirements: Node.js, npm and a running backend.

From the repository root:

    docker compose up -d --build
    cd frontend
    npm install
    npm run dev

Frontend: http://localhost:5173

Backend: http://localhost:8080

Swagger UI: http://localhost:8080/swagger-ui.html

## User Registration

New users can register through:

    POST /api/v1/auth/register

All registered users receive the CONTRIBUTOR role.
Administrative privileges cannot be assigned through
registration.

Registration follows the existing layered architecture:

- RegistrationController: HTTP request handling.
- RegistrationRequest: DTO and input validation.
- RegistrationService: business logic and transactions.
- Repositories: persistence operations.

Passwords are hashed using BCrypt. Registration is
protected by CSRF and rate limiting.

## Village Data Export and Import

The project includes a reusable PowerShell script:

    scripts/village-data.ps1

The exported dataset is stored in:

    docs/meera-public-village-data.json

The current dataset includes:

- 2 governorates.
- 10 villages.
- 5 referenced sources.
- 20 approved information records.

### Export

    powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\village-data.ps1 -Mode Export

### Import

Before importing, start the backend, initialize the
starter dataset and prepare an administrator account.

    powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\village-data.ps1 -Mode Import

The importer:

- Preserves UTF-8 Arabic text.
- Matches resources without relying on identical database IDs.
- Preserves existing village information by default.
- Skips matching records to prevent duplication.
- Uses the existing authenticated REST APIs.
- Requires independent review of newly imported records.

Local credentials and user accounts are not exported.

The importer is not transactional across all API calls.
A failed import may leave partially imported data.

Local verification successfully matched all 10 villages
and skipped 20 existing records without creating
duplicates.
Fresh-database import verification was completed successfully
on 2026-11-30 using an isolated Docker Compose environment.

First import results:

- Matched 2 governorates and 10 villages.
- Updated 4 village profiles.
- Created 1 new source.
- Created 17 new information records.
- Skipped 3 existing records.

Second import results:

- Updated villages: 0.
- Created sources: 0.
- Created records: 0.
- Skipped existing records: 20.

These results demonstrate successful import and repeat-run
idempotency for the tested dataset.

The original development database remained unaffected.


## Registration Testing

Registration integration tests use an isolated PostgreSQL
database through Testcontainers.

Covered scenarios:

- Successful registration and login.
- BCrypt password hashing.
- Duplicate username rejection.
- Password length validation.
- Privilege escalation prevention.
- CSRF protection.
- UTF-8 password byte-limit validation.

Run registration tests:

    .\mvnw.cmd "-Dtest=RegistrationApiTest" test

## Final Regression Testing — 2026-11-30

- Total automated tests: 385
- Passed: 385
- Failures: 0
- Errors: 0
- Skipped: 0
- Build status: SUCCESS
- Execution time: 4 minutes and 7 seconds

All backend regression tests passed after the registration
refactoring and OpenAPI documentation improvements.
