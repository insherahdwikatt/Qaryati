# Qaryati team handoff

## Current implementation and historical evidence

Qaryati is a Java 21 / Spring Boot modular monolith with PostgreSQL, Flyway V1–V8,
session authentication, source-linked review and transactional audit.
See [architecture](architecture.md), [database](database.md),
[authentication](authentication.md) and [authorization](authorization.md).

Historical records: the 2026-10-22 handoff recorded **232 passing tests** after
Docker startup resolved an initial environmental failure (2m55s, zero failures,
errors or skips); 2026-10-25 recorded 305 tests and local startup/migration checks;
2026-11-26 recorded 363 tests. The 2026-11-29 starter work recorded **379 passing
tests and successful packaging**, plus its separate packaged-launch check.
See [README](../README.md) and [starter verification](starter-data.md).
These are previous runs. No application tests, load tests, startup, browser/API
manual checks or development database checks were executed for this docs refresh.

## API reference

All paths below have prefix `/api/v1`. Page envelopes contain `content`, `page`,
`size`, `totalElements`, `totalPages`, `first`, `last`, `sort`, `direction`.
Filter and sort allowlists differ by endpoint; inspect the matching request DTO.

| Resource paths | Methods / response | Current access |
| --- | --- | --- |
| `/auth/csrf`, `/auth/login`, `/auth/me`, `/auth/logout` | GET token; POST form login; GET profile; POST logout | Profile authenticated; unsafe methods need CSRF |
| `/governorates` | GET array | Public |
| `/governorates` | POST `{nameAr,nameEn}`; 201 new / 200 existing | ADMINISTRATOR + CSRF; ambiguous/conflicting identity 409; [details](nablus-village-data.md#governorate-creation-api) |
| `/villages`, `/villages/search` | GET page; search adds q/governorateId | Public; collection is no longer an array |
| `/villages/suggest` | GET array, q/limit | Public; primary and alternative names |
| `/villages` and `/villages/{id}` | POST; GET/PUT/DELETE item | Public GET; ADMINISTRATOR writes |
| `/villages/{villageId}/names` and `.../names/{id}` | GET array/POST; PUT/DELETE item | Public GET; ADMINISTRATOR writes |
| `/villages/{villageId}/neighbors` and `.../neighbors/{neighborVillageId}` | GET array; PUT/DELETE link | Public GET; ADMINISTRATOR writes; directed, no automatic reverse link |
| `/sources` and `/sources/{id}` | GET page/POST; GET/PUT/DELETE item | ADMINISTRATOR including reads |
| `/source-references` | GET minimal source page, title q | CONTRIBUTOR/VERIFIER/ADMINISTRATOR |
| `/villages/{villageId}/sources` and `.../sources/{sourceId}` | GET array; PUT/DELETE link | ADMINISTRATOR including reads |
| `/audit-logs` | GET page/filters | ADMINISTRATOR |
| `/villages/{villageId}/population-records` | GET page/POST claim | Visibility-filtered GET; CONTRIBUTOR/ADMINISTRATOR creates |
| `.../population-records/{recordId}` | GET/PUT | Own PENDING replacement by CONTRIBUTOR/ADMINISTRATOR |
| `.../population-records/{recordId}/review` | POST | VERIFIER/ADMINISTRATOR, no self-review |
| `.../population-records/{recordId}/corrections` | POST successor | CONTRIBUTOR/ADMINISTRATOR, own reviewed claim |
| `.../population-records/{recordId}/conflicts` | GET comparison envelope | Population visibility policy |
| `/population-summaries/governorates` | GET aggregate | Public; approved managed claims |
| `/villages/{villageId}/history-entries` | GET page/POST | Visibility-filtered GET; authenticated persisted actor creates |
| `/villages/{villageId}/heritage-items` | GET page/POST | Same reviewed-content policy |
| `/villages/{villageId}/economic-activities` | GET page/POST | Same reviewed-content policy |
| `/villages/{villageId}/facilities` | GET page/POST | Same reviewed-content policy |
| Each of those four collections + `/{id}` or `/{id}/review` | GET/PUT item; POST review | Own PENDING update; ADMINISTRATOR review, no self-review |
| `/villages/{villageId}/geocode` and `.../geocode/apply` | GET suggestions; POST selected placeId | ADMINISTRATOR including lookup |

Get CSRF before login, keep the cookie, POST form-urlencoded username/password,
then fetch a fresh CSRF token. Send it on every POST/PUT/DELETE. Default session idle
timeout is 30 minutes; roles are a login-time snapshot. No role hierarchy or blanket
administrator bypass exists. See [authentication](authentication.md).

Village replacement requires nameAr; optional nameEn, governorateId, nameOrigin,
localAffiliation, locationDescription, latitude, longitude, elevationM and landAreaKm2
clear when omitted. See [village contracts](villages.md).
Population replacement wraps `{expectedVersion, claim}`; the other wrappers are
`{expectedVersion, entry}`, `{expectedVersion, item}`, `{expectedVersion, activity}`
and `{expectedVersion, facility}`. Reviews use expectedVersion, decision
(APPROVE/REJECT) and reason (required for rejection).

Population collection filtering uses **status**; other reviewed content uses
**verificationStatus**. Public reads expose approved managed records. Population
VERIFIER/ADMINISTRATOR can inspect private records; contributors see their own plus
approved records. For history/heritage/economy/facilities, only ADMINISTRATOR has
reviewer visibility; other persisted actors see their own plus approved content.
VERIFIER alone cannot review those modules. Self-review is forbidden even for an
administrator. Reviewed records cannot be overwritten; population supports correction
lineage, the other four modules have no correction or delete endpoint.

OpenAPI is implemented at `/v3/api-docs` and Swagger UI at `/swagger-ui.html`, when
enabled (off by default in prod). Exact generated status codes, schemas and protected
GET permissions still require runtime verification. Static inspection shows the
customizer adds security mainly to unsafe methods; it does not establish every
protected GET grant. SecurityConfig and service rules remain authoritative.

## Requirements coverage

Identifiers refer to [requirements](requirements.md). Team policies are not extra
instructor requirements; the original rubric was unavailable for independent checking.

| Requirement | Current evidence / limits |
| --- | --- |
| FR-01, FR-02 | Identity/geography DTOs, search/page, alternative names, directed neighbors; related resources are separate endpoints |
| FR-03 | Population history, source/date validation, review, conflicts and correction lineage; no canonical winner |
| FR-04 | Source-linked history and heritage APIs with review |
| FR-05 | Source-linked economic activity and facility APIs with review |
| FR-06 | Nominatim port/adapter, timeouts, bounded retry, pacing, success cache and explicit coordinate selection |
| FR-07 | Persisted roles, ownership, separate review, provenance and transactional audit; module permissions differ |
| API-01 | Versioned routes, DTO validation, ProblemDetail and OpenAPI/Swagger UI; generated contract audit remains open |
| DATA-01 | V1–V8, ERD, ORM, native name suggest and population-summary examples |
| NFR-01 | Modular monolith; actual layering exceptions documented in architecture |
| NFR-02 | BCrypt, sessions/CSRF, CORS, rate limiting, request IDs, logs, Caffeine and dev/test/prod profiles |
| NFR-03 | Test sources cover rules/security/persistence/external failures; dated results above are historical |
| NFR-04 | Read/write k6 scenarios and populated report; unavailable raw exports prevent independent reanalysis here |
| Process/documentation | Six ADRs and guides; instructor acceptance, PR participation and final submission evidence require team checking |

## Data, performance and configuration

The [starter guide](starter-data.md) describes prerequisites and the explicit import:

```powershell
docker compose -f compose.yaml -f compose.starter.yaml --profile starter run --build --rm starter
```

Normal startup never imports it. An existing enabled administrator authenticates the
command. Reviewable claims start PENDING and require another eligible local reviewer;
Git distributes facts/tooling, not local approvals. Coordinates and several optional
fields remain null; the dataset does not populate every module.

Synthetic SEED- fixtures and k6 writes are separate from curated real starter facts.
The [performance report](performance.md) records 2026-11-26 environment/settings,
avg/p95, throughput, errors, query plans, host drift and before/after comparisons.
Reported read throughput is about 100 req/s, writes about 9.7 req/s, with zero errors;
suggest p95 improved 19.26 to 8.42 ms (32.25 to 8.42 ms back to back).
Think time limits throughput; this is not maximum capacity. Raw exports under
perf/results are Git-ignored and were unavailable here. Retain CSV samples, summary
JSON, logs, settings, versions and commit IDs outside Git. Larger-scale index behavior
and search optimization still need separate measurements. See [k6 guide](../perf/README.md).

Rate limits default to 10 login attempts/minute/IP and 60 unsafe API requests/minute
per username (anonymous by IP), returning 429/Retry-After. Request correlation uses
X-Request-Id; access logs omit bodies and query strings. Caffeine caches public
governorate lists and village details, not private review responses. Limits/caches
are process-local; a separate importer cannot evict a running app's cache.

Dev is default. Test disables cache/rate limiting/external geocoding by default;
individual tests can override this. Prod requires DB settings, uses structured logs,
health-only actuator exposure and disables API docs by default. Health/info require
authentication when exposed. See [README](../README.md) for configuration variables.

**Compose passes QARYATI_SESSION_COOKIE_SECURE=false by default, overriding the prod
profile default.** An HTTPS deployment must explicitly set it true and verify TLS,
proxy/trusted forwarded headers and cookies. Selecting prod is insufficient.

Confirm deployment CORS origins, provider identification/contact/limits, rate limits,
backup/session strategy and retained evidence. User administration and immediate
session-authority refresh remain unimplemented. Frontend/cloud deployment are optional.
Do not infer development DB contents or migration state from source/Testcontainers.
Manual API checks, account provisioning, importing and reviewing data are separate
explicit actions; none were performed during this documentation task.
