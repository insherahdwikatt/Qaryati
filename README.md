# Qaryati

Qaryati is an API-centric platform for organizing and providing reliable information about Palestinian villages.

## Project Scope

The platform manages village identity, geography, population, history,
heritage, economic activities, public facilities, and their sources.

The project also includes authentication, authorization, review workflows,
and audit records. External geographic API integration remains planned.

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
- REST API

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
- Flyway database migrations through V7.
- Docker Compose setup for Spring Boot and PostgreSQL.

Verification on 2026-10-25:

- 305 automated tests passed.
- Zero failures, errors, or skipped tests.
- Docker application startup succeeded.
- Existing local database migrated successfully from V3 through V7.
- The public village collection responded successfully.

External geographic API integration, performance measurements, and further
documentation work remain outstanding. Test counts do not represent a
project completion percentage.

## API Overview

All application API paths below use the `/api/v1` prefix.

### Villages

- Governorates: `/api/v1/governorates`
- Village collection: `/api/v1/villages`
- Village search: `/api/v1/villages/search`
- Village details: `/api/v1/villages/{id}`

Village reading is public. Village creation, replacement, and deletion
require an administrator. Deletion is blocked when dependent records exist.

The village collection is paginated and sortable (`page`, `size`, `sort`, `direction`)
and returns the same page envelope as `/search`. An empty database returns an empty `content` array.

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
| V1 | Initial schema |
| V2 | Provenance and audit changes |
| V3 | Population workflow and legacy handling |
| V4 | History review workflow |
| V5 | Heritage review workflow |
| V6 | Economic activity sources and review workflow |
| V7 | Facility sources and review workflow |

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

- [API errors and validation](docs/api-errors.md)
- [Authentication](docs/authentication.md)
- [Authorization](docs/authorization.md)
- [Village API](docs/villages.md)
- [Sources, provenance and auditing](docs/sources-provenance-audit.md)
- [Population API](docs/population.md)
- [Team handoff](docs/team-handoff.md)

Some linked guides describe earlier milestones and may not yet cover the
new content modules. Use this README alongside the current controllers,
request/response classes, migrations, and tests.

## Remaining Work

- External geographic API integration.
- Performance testing, measurements, and documented findings.
- Expanded API examples and documentation for the newer modules.
- Updated diagrams, team handoff, and requirement-by-requirement verification.
- Further operational and security work identified during final review.

Remaining work should be assigned across the team before claiming overall
project completion.