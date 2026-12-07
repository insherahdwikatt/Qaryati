# Qaryati | قريتي

Qaryati is a web platform for exploring and documenting Palestinian villages. It brings together village identity, geography, population, history, heritage, economic activities, facilities, and supporting sources.

The platform combines public browsing with authenticated contributions, independent review, and audit records.

## Project Links

| Resource | Link |
|---|---|
| Live Website | https://qaryati-five.vercel.app/ |
| Backend | https://qaryati-api-mh.azurewebsites.net |
| API Base | https://qaryati-api-mh.azurewebsites.net/api/v1 |
| Public API Documentation | https://ydz42ovs0s.apidog.io/ |
| Project Wiki | https://github.com/insherahdwikatt/Qaryati/wiki |

Public browsing and API documentation do not require an invitation. Protected operations require authentication and appropriate permissions.

## Team

- Insherah Dwikat
- Raya Barakat
- Meera Istetieh
- Masoud Hammouz

Qaryati was developed collaboratively through requirements analysis, design, implementation, data preparation, testing, integration, deployment, and documentation.

## Main Features

- Village browsing, searching, suggestions, and governorate filtering.
- Village profiles with available geographic information.
- Alternative village names and directed neighbor relationships.
- Source management and village-source citations.
- Source-backed population records, competing claims, reviews, and corrections.
- Reviewed history, heritage, economic activity, and facility contributions.
- Public registration, session authentication, and role-based authorization.
- Audit records for supported changes.
- Administrator-controlled coordinate lookup and application through Nominatim.
- Arabic RTL frontend with an interactive village atlas.
- Village cards that can be printed or saved as PDF.
- Explainable similar-village recommendations.
- Side-by-side village comparison.
- Historical timelines and geographic neighbor suggestions.
- Public data completeness indicators and an administrative data-quality dashboard.

Missing information remains distinguishable from measured values. Recommendations and completeness indicators do not certify factual accuracy.

## Technology Stack

| Area | Technologies |
|---|---|
| Backend | Java 21, Spring Boot, Spring Web MVC |
| Persistence | PostgreSQL, Spring Data JPA, Hibernate, Spring JDBC |
| Schema management | Flyway |
| Security | Spring Security, HTTP sessions, CSRF, BCrypt |
| Frontend | React, JavaScript, JSX, Vite, CSS |
| Mapping | Leaflet, Leaflet.markercluster, OpenStreetMap |
| Caching | Spring Cache and Caffeine |
| Testing | JUnit, Spring Boot Test, MockMvc, Testcontainers, Node.js tests |
| Performance | k6 and PostgreSQL query-plan analysis |
| Documentation | springdoc-openapi, Swagger UI, Apidog, Markdown, Mermaid |
| Build and deployment | Maven Wrapper, Docker, Docker Compose, Vercel, Microsoft Azure |
| Collaboration | Git and GitHub |

## Architecture

The backend uses a modular monolith organized primarily by feature.

Most workflows follow:

```text
Controller → Service → Repository or SQL Query → PostgreSQL
```

Shared infrastructure provides authentication, authorization, validation, error handling, auditing, caching, logging, and rate limiting.

The React frontend is deployed separately from the Spring Boot backend:

- **Vercel:** frontend hosting.
- **Microsoft Azure:** backend and PostgreSQL database hosting.
- **PostgreSQL:** persistent application data.
- **Apidog:** public API documentation.

The frontend reads its API base from `VITE_API_URL`. The Vercel configuration forwards `/api` requests to the Azure backend.

See [Architecture](https://github.com/insherahdwikatt/Qaryati/wiki/Architecture) for diagrams and design justification.

## Repository Structure

| Path | Contents |
|---|---|
| `src/main/java/com/qaryati/` | Backend feature modules and shared infrastructure |
| `src/main/resources/` | Application configuration and resources |
| `src/main/resources/db/migration/` | Flyway SQL migrations |
| `src/test/` | Backend tests and test resources |
| `frontend/` | React application, assets, and frontend tests |
| `docs/` | Technical guides, dataset documentation, and development records |
| `docs/adr/` | Architecture Decision Records |
| `scripts/` | Data import, export, and verification tools |
| `perf/` | k6 workloads and instructions |
| `Dockerfile` | Backend container build |
| `compose.yaml` | Local backend and PostgreSQL services |
| `frontend/vercel.json` | API forwarding configuration |

## Local Installation

### Requirements

- Git.
- Docker Desktop with Docker Compose, running.
- Node.js compatible with the project's Vite version, and npm.
- Java 21 for running Maven directly and executing backend tests.

The backend Docker build provides its own Java environment. Maven Wrapper is included.

### Clone

```powershell
git clone https://github.com/insherahdwikatt/Qaryati.git
cd Qaryati
```

### Configure the Local Database Password

Run in the PowerShell session used for Docker Compose:

```powershell
$dbSecret = Read-Host "Local database password" -AsSecureString
$env:QARYATI_DB_PASSWORD = [System.Net.NetworkCredential]::new("", $dbSecret).Password
Remove-Variable dbSecret
```

For an existing database volume, use its existing password. Changing the environment variable does not change the stored PostgreSQL password.

Do not commit passwords or secret environment files.

### Start PostgreSQL and the Backend

```powershell
docker compose up -d --build
docker compose ps
docker compose logs --tail=100 app
```

Confirm successful application startup and database migration.

| Local Service | Address |
|---|---|
| Backend | http://localhost:8080 |
| API base | http://localhost:8080/api/v1 |
| PostgreSQL from the host | localhost:5433 |
| PostgreSQL inside Compose | postgres:5432 |

Flyway applies pending schema migrations at startup. Starting the application does not automatically import every curated dataset.

### Start the Frontend

In a separate terminal:

```powershell
cd frontend
npm ci
$env:VITE_API_URL = "http://localhost:8080/api/v1"
npm run dev
```

Open the address printed by Vite.

Docker Compose does not start the React development server.

### Stop and Resume

```powershell
docker compose stop
docker compose start
```

To rebuild after backend changes:

```powershell
docker compose up -d --build
```

The database uses a persistent named volume. Avoid removing that volume unless intentionally deleting its data.

Compose commands requiring environment configuration must run in a terminal where the required variables are set.

## Deployment Configuration

The frontend is hosted on Vercel. The Spring Boot backend and PostgreSQL database are hosted on Microsoft Azure.

For the Vercel forwarding arrangement, build the frontend with:

```text
VITE_API_URL=/api/v1
```

`frontend/vercel.json` forwards:

```text
/api/:path* → https://qaryati-api-mh.azurewebsites.net/api/:path*
```

Vite incorporates environment settings during the build. Updating them requires rebuilding the frontend.

The backend supports development, test, and production profiles.

| Setting | Purpose |
|---|---|
| `SPRING_PROFILES_ACTIVE=prod` | Select production configuration |
| `QARYATI_DB_URL` | PostgreSQL JDBC URL |
| `QARYATI_DB_USERNAME` | Database username |
| `QARYATI_DB_PASSWORD` | Database password |
| `QARYATI_PORT` | Application port |
| `QARYATI_SESSION_COOKIE_SECURE` | Secure session-cookie flag |
| `QARYATI_CORS_ALLOWED_ORIGINS` | Exact allowed browser origins |
| `QARYATI_API_DOCS_ENABLED` | OpenAPI and Swagger availability |

The production profile requires database connection settings and enables secure session cookies by default. Configure database TLS according to the database host's requirements.

The local Compose setup defaults to development. Switching its profile alone is not a complete production deployment procedure.

## API Documentation

The public API reference is available through [Apidog](https://ydz42ovs0s.apidog.io/).

When enabled, local documentation is available at:

- http://localhost:8080/swagger-ui.html
- http://localhost:8080/v3/api-docs

The production profile disables these endpoints by default unless `QARYATI_API_DOCS_ENABLED=true`.

### Example Public Request

```bash
curl --request GET \
  'https://qaryati-api-mh.azurewebsites.net/api/v1/villages?page=0&size=10'
```

### Resource Areas

The API includes governorates, villages, names, neighbors, sources, population records, history, heritage, economic activities, facilities, authentication, geocoding, and audit queries.

Exploration endpoints include:

| Feature | Endpoint |
|---|---|
| Recommendations | `GET /api/v1/villages/{id}/recommendations` |
| Comparison | `GET /api/v1/villages/compare?ids=1,2,3` |
| Timeline | `GET /api/v1/villages/{id}/timeline` |
| Nearby suggestions | `GET /api/v1/villages/{id}/neighbors/suggestions` |
| Completeness indicators | `GET /api/v1/villages/{id}/data-quality` |
| Administrator report | `GET /api/v1/admin/data-quality/report` |

Example IDs must be replaced with IDs available in the target database. Comparison supports two to four villages.

## Authentication and Authorization

Authentication uses server-side HTTP sessions. Accounts and roles are stored in PostgreSQL; HTTP sessions are not persisted in database tables by the current implementation.

Passwords are hashed using BCrypt.

### Session and CSRF Flow

1. Request `GET /api/v1/auth/csrf`.
2. Preserve the session cookie and token.
3. Submit form-encoded credentials to `POST /api/v1/auth/login` with the CSRF header.
4. Preserve the updated session cookie.
5. Request a fresh CSRF token after login.
6. Include the session cookie and current token in subsequent protected writes.

Registration and logout also require valid CSRF tokens.

### Roles

- **CONTRIBUTOR:** population submissions and permitted contribution operations.
- **VERIFIER:** population review permissions.
- **ADMINISTRATOR:** village management, source management, content review, and administrative operations.

History, heritage, economy, and facility submissions allow authenticated persisted users, with ownership and pending-state restrictions. Their review operations require an administrator.

New registrations receive CONTRIBUTOR only. Registration cannot assign administrative privileges.

Unmatched routes are denied. Administrators do not bypass self-review or ownership restrictions.

See [Security and Authorization](https://github.com/insherahdwikatt/Qaryati/wiki/Security-and-Authorization).

## Contributions, Sources, and Review

Workflow-managed contributions start as `PENDING`.

- Public views expose approved content according to endpoint visibility rules.
- Authors can access their own contributions.
- Authorized reviewers can approve or reject eligible submissions.
- Self-review is prohibited.
- Rejections require a reason.
- Updates and reviews use version checks.
- Population corrections preserve links to earlier records.
- Supported changes produce audit records.

Geographic neighbor suggestions are separate from documented neighbor relationships. Suggestions do not automatically create stored links.

## Database and Migrations

PostgreSQL stores geographic profiles, source references, contributions, users, roles, and audit records.

Flyway migrations define the schema and its evolution. Hibernate validates the schema rather than automatically changing it.

The migrations cover:

- Core geographic, content, account, and audit tables.
- Village-source associations.
- Review workflows and population correction lineage.
- Trigram indexes supporting name lookup.

Do not edit applied migrations. Introduce subsequent schema changes through new migrations.

See [Database Design](https://github.com/insherahdwikatt/Qaryati/wiki/Database-Design).

## Curated Data Import and Export

Curated datasets and their source documentation include:

- `docs/meera-public-village-data.json`
- `docs/nablus-village-data.json`
- `docs/village-enrichment.md`
- `docs/nablus-village-data.md`
- `docs/starter-data.md`

The PowerShell tool uses the authenticated REST API:

```text
scripts/village-data.ps1
```

Example local import:

```powershell
.\scripts\village-data.ps1 `
  -Mode Import `
  -DataFile .\docs\nablus-village-data.json `
  -BaseUrl http://localhost:8080/api/v1
```

The script prompts for an administrator account belonging to the target application.

The importer supports Arabic UTF-8 content, matches resources without assuming identical database IDs, and skips matching records to avoid duplication.

It performs multiple API requests rather than one transaction across the entire dataset. A failed import can leave partially imported content.

New workflow-managed records require review. Accounts and credentials are not exported with village datasets.

Deploying code does not transfer local database records or review decisions to the published environment.

## Testing

### Backend

```powershell
.\mvnw.cmd test
```

Database integration tests use disposable PostgreSQL instances through Testcontainers. Java 21 and Docker are required.

Example targeted run:

```powershell
.\mvnw.cmd "-Dtest=RegistrationApiTest" test
```

Reports are generated under `target/surefire-reports/`.

### Frontend

From `frontend`:

```powershell
npm ci
npm run lint
npm run build
node --test src/villageCard.test.mjs
```

Browser and print-preview checks complement automated tests for presentation behavior.

Historical test results in `docs/` describe their dated revisions. They should not be treated as a newly executed result for every later version.

The Dockerfile packages the backend with `-DskipTests`; a successful image build does not establish a complete test-suite pass.

## Performance

k6 workloads are provided in:

- `perf/read-heavy.js`
- `perf/write-oriented.js`
- `perf/analytics-read.js`

The [performance report](docs/performance.md) documents the local workload study, suggestion-query bottleneck, query rewrite, and before-and-after measurements.

The report distinguishes query-rewrite gains from actual index usage and records environmental limitations. Its synthetic workloads include think time and are not maximum-capacity estimates or measurements of the published hosting environment.

Use disposable databases for write-oriented load tests.

## External Integrations

- **OpenStreetMap:** map tiles and geographic links.
- **Nominatim:** administrator-controlled coordinate lookup, with timeouts, pacing, eligible retries, and caching.
- **Wikimedia Commons:** attributed village photographs.

ARIJ, PCBS, UNESCO, and other documented references support curated village information. They are research sources rather than automatically queried runtime APIs.

## Development Workflow

Before updating a checkout:

```powershell
git branch --show-current
git status --short
git fetch origin
```

Preserve local changes before merging. Develop on the appropriate branch and review intended changes before committing.

```powershell
git diff --cached
git diff --cached --check
```

Push the branch and use a pull request to integrate changes into `main`.

Database content, hosting configuration, and published API documentation have separate update workflows.

## Documentation

The [Project Wiki](https://github.com/insherahdwikatt/Qaryati/wiki) provides the organized system documentation.

Repository guides include:

- [API errors and validation](docs/api-errors.md)
- [Authentication](docs/authentication.md)
- [Authorization](docs/authorization.md)
- [Village API](docs/villages.md)
- [Sources, provenance, and auditing](docs/sources-provenance-audit.md)
- [Population API](docs/population.md)
- [Architecture](docs/architecture.md)
- [Database design](docs/database.md)
- [Architecture decisions](docs/adr/)
- [Performance report](docs/performance.md)
- [k6 instructions](perf/README.md)
- [Data quality](docs/data-quality.md)
- [Recommendations](docs/recommendations.md)
- [Village comparison](docs/village-comparison.md)
- [Timeline and neighbor suggestions](docs/timeline-and-neighbor-suggestions.md)
- [Curated starter data](docs/starter-data.md)
- [Nablus dataset](docs/nablus-village-data.md)
- [Team handoff](docs/team-handoff.md)

Some guides retain dated milestone records. Consult their scope alongside the current implementation.

## Operational Notes

- Unknown or conflicting evidence should remain explicit.
- New imported contributions require independent review.
- Session authorities are captured at login; role changes require a new login.
- Sessions, caches, and rate limits are process-local.
- External map and geocoding availability depends on their providers.
- Credentials and private hosting settings must remain outside public documentation.
