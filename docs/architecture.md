# Qaryati architecture

## Current structure

Qaryati is a Java 21 / Spring Boot modular monolith: one deployable application,
one PostgreSQL database and feature packages under `com.qaryati`. Controllers handle
HTTP DTOs and validation; services enforce rules and transaction boundaries;
repositories implement persistence. These responsibilities live in flat feature
packages, not separate api/application/domain/infrastructure directories.

```mermaid
flowchart TD
    Client[HTTP client] --> Filters[Correlation / security / rate limiting / CSRF]
    Filters --> Controllers[Feature controllers and DTO validation]
    Controllers --> Services[Feature services and method security]
    Services --> Ports[Other module service entry points]
    Services --> Repositories[JPA repositories and selected native reads]
    Services --> Audit[AuditService: mandatory existing transaction]
    Repositories --> DB[(PostgreSQL shared schema V1-V8)]
    Audit --> DB
    Services --> Geocoder[Geocoding port / Nominatim adapter]
    Geocoder --> Provider[External HTTP provider]
    Services --> Cache[Caffeine public-read caches]
    Import[Explicit starter command] --> Services
```

## Modules and dependency direction

| Package | Responsibility |
| --- | --- |
| governorate | Governorate lookup and public list |
| village | Identity, search, details, alternative names, directed neighbors, read-only geographic neighbor suggestions and source links |
| dataquality | Village evidence coverage scoring (6 dimensions) and administrator coverage gap report |
| recommendation | Explainable content-based village recommendations using Strategy Pattern and single-CTE bulk SQL |
| comparison | Multi-village (2–4) side-by-side comparison preserving competing population claims and guarded derived insights |
| timeline | Chronological timeline combining explicitly dated approved history and effective approved population claims |
| population | Dated claims, visibility, review, conflicts, correction lineage and summaries |
| history, heritage, economy, facility | Source-backed content, ownership, pending updates and administrator review |
| source | References, source management and safe deletion |
| audit | Actor-attributed change records and administrator queries |
| user | Persisted users/roles, DAO authentication, current actor and opt-in provisioning |
| geography | Geocoding port, Nominatim adapter, suggestions and explicit coordinate application |
| starter | Offline dataset validation, authenticated explicit import, matching and receipt |
| seed | Opt-in synthetic dev performance fixtures |
| config, shared | Security, errors, logging, caching, configuration and common contracts |

Controllers depend on services; services normally use their own repositories and
other modules' service entry points. Content modules check village/source existence
and call audit; geography applies coordinates through VillageService. Cross-module
consistency also depends on shared database foreign keys.

Actual exceptions: GovernorateController returns entities rather than a DTO.
Rules live in services operating on JPA entities, not a persistence-independent
rich domain model. Native suggest and population-summary repositories read across
tables. The starter importer uses native matching reads and inserts governorates
directly because no governorate write service exists; other mutations use existing
services. DevSeedDataRunner writes synthetic fixtures directly with SQL and bypasses
normal audit. Package boundaries are conventions, not enforced module isolation.
PopulationSummaryController also calls its repository directly for a read-only
aggregate, rather than going through a service.

## Transactions, review and audit

Write services use Spring transactions, flush to expose constraint failures and
record required audit in the same transaction. AuditService requires an existing
transaction; audit failures roll back the business change. Audit targets use type/ID
without a target FK, so history survives deletion; actors retain a user FK.
No-op updates avoid new audit events. Foreign keys block unsafe deletion rather
than cascading away evidence. Village/source updates use row locks; reviewed claims
also use expectedVersion checks and versioned persistence to reject stale writes.

Population permits CONTRIBUTOR/ADMINISTRATOR creation and own pending replacement;
VERIFIER/ADMINISTRATOR may review another actor's pending claim. Corrections create
successor claims. The other four content modules allow authenticated persisted
actors to create and replace their own pending content, but only ADMINISTRATOR may
review. Self-review is forbidden in all review workflows. Population filters use
`status`; other reviewed content uses `verificationStatus`. Private visibility is
module-specific. See [authorization](authorization.md).

The starter import holds matching/content/receipt work in one transaction;
reruns use a dataset receipt and stop on ambiguity rather than overwrite local work.
It creates reviewable claims as PENDING. Git does not carry local approvals.

## Persistence and queries

Flyway owns V1–V8; Hibernate validates the schema rather than creating it. V2 adds
village_sources, V3–V7 add review models and V8 adds pg_trgm/GIN name indexes.
See the [ERD and native SQL](database.md). Village list/search return page envelopes;
details are a core DTO with related resources served separately. Search includes
alternative names; neighbors are directed. Native suggest ranks matching names;
population summary uses approved claims and competing ranges without choosing a
canonical winner. The [performance report](performance.md) explains measured query
rewrite gains and why the small fixture did not yet select GIN indexes.

## External integration and caching

The geography adapter isolates Nominatim behind a port. Defaults are 2-second
connect and 5-second read timeouts, at most three attempts for eligible transient
failures, backoff, one-second request spacing and a 24-hour success cache.
Administrators select `placeId` to apply coordinates; provider/place provenance
is recorded in the village audit transaction. Provider failures become controlled
503 responses. See [ADR-006](adr/ADR-006-external-geocoding.md).

Caffeine caches public governorate lists and village details (default maximum 5000,
expiry after write 10 minutes); private review responses are not cached. Cache advice
wraps transaction advice so normal write eviction happens after commit. Caches and
rate-limit buckets are process-local. A separate importer process cannot evict an
already running application's cache; restart it or wait for expiry.

## Security and configuration

DAO authentication uses BCrypt cost 12, persisted roles and server-side sessions;
there is no JWT. CSRF protects unsafe requests including login/logout. Session roles
are a login-time snapshot; idle timeout defaults to 30 minutes. Exact-origin CORS,
HTTP allowlisting and method checks complement ownership/state checks. Rate limits
default to 10 login attempts/minute/IP and 60 unsafe API requests/minute per username
(anonymous by IP), returning 429/Retry-After. Request correlation uses X-Request-Id
and MDC; access logs record path/status/duration without bodies or query strings.
See [authentication](authentication.md) and [API errors](api-errors.md).

Shared and dev/test/prod YAML configure database, cache, CORS, limits, logs and
geocoding via environment variables. Dev is default; test disables cache, rate limiting
and external geocoding by default. Prod requires DB settings, enables structured logs,
exposes health only and disables OpenAPI/Swagger by default. When enabled, docs use
`/v3/api-docs` and `/swagger-ui.html`. Exact generated schemas/statuses/protected GET
permissions still need runtime checking; static configuration is not that evidence.

Compose supplies `QARYATI_SESSION_COOKIE_SECURE=false` by default, overriding prod's
true default. HTTPS deployments must explicitly set it true and verify TLS,
trusted forwarded headers and proxy behavior. No deployment is implied here.

## Evidence and decisions

The [2026-11-26 report](performance.md) contains read/write k6 metrics, query plans,
bottleneck analysis and before/after comparisons. Raw exports are ignored by Git
and were unavailable for this review; results were not independently reproduced.
Retain CSV samples, summary JSON, logs, settings, versions and commit IDs outside Git.
Synthetic performance fixtures are separate from [curated starter data](starter-data.md),
whose coordinates and several optional fields remain null.

Historical ADRs retain their original context:

- [ADR-001: Technology stack](adr/ADR-001-technology-stack.md)
- [ADR-002: Modular monolith](adr/ADR-002-modular-monolith.md)
- [ADR-003: Session authentication](adr/ADR-003-session-authentication.md)
- [ADR-004: Transactional provenance and auditing](adr/ADR-004-transactional-provenance-auditing.md)
- [ADR-005: Population review and competing evidence](adr/ADR-005-population-review-and-competing-evidence.md)
- [ADR-006: External geocoding](adr/ADR-006-external-geocoding.md)
- [ADR-007: Content-based village recommendation engine](adr/ADR-007-content-based-recommendation-engine.md)
- [ADR-008: Multi-village comparison preserving competing evidence](adr/ADR-008-village-comparison-and-competing-evidence.md)
