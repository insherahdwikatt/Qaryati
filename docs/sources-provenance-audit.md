# Phase 6: sources, village provenance and transactional auditing

Phase 7 update: [population.md](population.md) now implements record-specific source
evidence, review/corrections and POPULATION_RECORD audits (CREATE/UPDATE/APPROVE/
REJECT/CORRECT). Full source/provenance metadata routes below stay administrator-only.
A separate C/V/A source-reference lookup exposes only id/title/type/publicationDate;
approved population DTOs deliberately publish those limited references. V3 is now the
next migration; Phase 6 verification and deferred-scope statements below describe
the historical Phase 6 checkpoint, not current population feature availability.

The inspected Raya checkout had no source, association or audit implementation
outside the V1 tables. This phase adds one source module and one audit module;
provenance belongs to the existing village module. No unmerged branch is assumed
to be present. Source/provenance examples are synthetic, not factual references.

The original instructor specification/rubric is unavailable. The requirements
mapping below uses the repository baseline and does not claim full compliance
against that original source.

## Endpoints and permissions

| Method and path | Result | Permission |
| --- | --- | --- |
| GET `/api/v1/sources` | 200 SourcePageResponse; always a pagination object | ADMINISTRATOR |
| GET `/api/v1/sources/{id}` | 200 SourceResponse | ADMINISTRATOR |
| POST `/api/v1/sources` | 201 SourceResponse + Location | ADMINISTRATOR + CSRF |
| PUT `/api/v1/sources/{id}` | 200 SourceResponse; full replacement | ADMINISTRATOR + CSRF |
| DELETE `/api/v1/sources/{id}` | 204, or 409 if referenced | ADMINISTRATOR + CSRF |
| GET `/api/v1/villages/{villageId}/sources` | 200 association array, ordered by sourceId | ADMINISTRATOR |
| PUT `/api/v1/villages/{villageId}/sources/{sourceId}` | 201 + Location when linked; 200 on replacement/repetition | ADMINISTRATOR + CSRF |
| DELETE `/api/v1/villages/{villageId}/sources/{sourceId}` | 204; also 204 if already absent | ADMINISTRATOR + CSRF |
| GET `/api/v1/audit-logs` | 200 AuditPageResponse | ADMINISTRATOR |

These are explicit **restrictive fallbacks requiring policy confirmation**, not
instructor-mandated role assignments. No source-read contract previously existed;
the draft policy did not approve public access to source metadata. Accordingly,
source and provenance reads are also administrator-only, including nested source
metadata. CONTRIBUTOR, VERIFIER and roleless accounts receive 403. Anonymous
protected reads return 401. Mutations without valid CSRF may return 403 before
authentication/authorization; with valid anonymous CSRF they return 401.

Request and service-level authorization agree. No audit mutation endpoint exists,
including for administrators. Unmatched routes remain denied; there is no role
hierarchy or universal administrator bypass. Existing public village collection,
details and search contracts remain unchanged. In particular `/api/v1/villages`
still returns an array. No existing source array contract was replaced.

## Source fields, validation and replacement

SourceRequest/SourceResponse fields are title, sourceType, authorOrOrganization,
url, publicationDate and citationDetails; responses additionally contain id.
Only title is required and must be nonblank. The documented source-type vocabulary
is book, report, website, archive, other, in lowercase; sourceType may be null.
This adopts the draft database vocabulary without inventing additional mandatory
metadata. Strings are preserved, not silently trimmed/truncated. V1 VARCHAR/TEXT
columns have no application-specific length caps. Titles and URLs are not unique.

publicationDate is an optional ISO local date, e.g. `2026-01-15`. No past-only rule
is documented, so future publication dates are accepted too. A provided URL must
be an absolute HTTP/HTTPS URI with a host, valid port and no user-info credentials.
Null is accepted; an empty URL, relative path, unsupported scheme or embedded
username/password is rejected. A stored URL is **metadata only**: validation never
fetches it, follows redirects, performs DNS lookup or crawls a site. No network
integration is added. Do not enter secrets in citation/author/title fields.

POST and PUT example:

```json
{
  "title":"Synthetic source P6-DEMO",
  "sourceType":"report",
  "authorOrOrganization":"Synthetic Test Organization",
  "url":"https://example.invalid/synthetic-report",
  "publicationDate":"2026-01-15",
  "citationDetails":"Synthetic catalog reference, not a factual citation"
}
```

If assigned ID 123, the response has these fields plus `"id":123`, and POST's
Location ends `/api/v1/sources/123`. **PUT replaces all mutable fields**: omitted
or explicit null optional fields clear earlier values. For example
`{"title":"Synthetic source P6-DEMO updated"}` clears type, author, URL, date and
citation. IDs, roles, actor IDs, timestamps and unknown JSON properties are
rejected (400), not bound to entities. Invalid values, dates, types or identifiers
use the existing ProblemDetail contract. Missing resources return 404.

GET `/api/v1/sources` supports q (case-insensitive literal contains across title
OR authorOrOrganization), optional sourceType, page (default 0), size (default 20,
1–100), sort (id/title/publicationDate, default id), direction (asc/desc, default
asc). Search text is stripped at its edges and case-folded; blank means no text
filter. `%`, `_` and backslash are literal, escaped LIKE characters. Filters
combine with AND. All filtering/paging/sorting uses parameterized JPA Criteria
in PostgreSQL. Non-id sorts add ascending id as a unique tie-breaker. Native
PostgreSQL null ordering applies to optional publicationDate. Invalid options or
an offset greater than 2147483647 return 400; an out-of-range page returns empty
content and the real totals. There is no source URL/citation-content search.

Page shape (content contains complete source DTOs):

```json
{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0,"first":true,"last":true,"sort":"id","direction":"asc"}
```

## Village-level provenance

V2 creates village_sources with a generated stable association ID, village_id,
source_id, optional citation_details, and database-generated linked_at. A unique
(village_id, source_id) constraint prevents duplicate associations. Both FK
constraints reject parent removal and do not cascade. The generated association
ID gives audit history a stable target after unlinking. Existing V1 is untouched.

PUT accepts only `{"citationDetails":"Synthetic pages 10–11"}`. The body is
required; `{}` or an explicit null clears the citation. This metadata is the
village-specific citation; Source.citationDetails remains the catalog/global
reference. Ownership, verification and actor fields are not accepted. Both
resources must exist, including on unlink; missing village/source is 404.

Creation returns 201 and Location pointing at the association URI. An existing
association returns 200 with the same ID; a changed citation replaces metadata,
while an identical PUT emits no duplicate event. DELETE removes only the link,
never its source or village. Repeating an unlink returns 204 without another
event if both resources still exist.

Association responses are:

```json
{
  "id":456,"villageId":789,"sourceId":123,"citationDetails":"Synthetic pages 10–11",
  "source":{"id":123,"title":"Synthetic source P6-DEMO","sourceType":"report","authorOrOrganization":"Synthetic Test Organization","url":"https://example.invalid/synthetic-report","publicationDate":"2026-01-15","citationDetails":"Synthetic catalog reference, not a factual citation"}
}
```

Listing returns an array of these records (or []). It batch-loads source response
DTOs through SourceService, without a cross-module repository or entity graph in
the response. This array is not yet paginated. A link states only **village-level
provenance**. It does not verify individual fields or supply evidence for a
population/history record; no field-level provenance or review workflow is claimed.

Mutations lock the village before checking/changing its association. Concurrent
identical API PUTs serialize into one 201 and one 200 with one LINK event; metadata
changes serialize separately. Database uniqueness remains the final safeguard
against writers outside that protocol. A precisely identified duplicate-key race
from such a writer returns 409 and can be retried with PUT; missing-parent FK
races return 404. Unrelated persistence errors are not automatically 409.

## Safe source and village deletion

Source DELETE rejects 409 when a source is referenced by village_sources,
population_records, history_entries or heritage_items. Only SQLSTATE 23503 with
one of the four actual FK names maps to that conflict. It never cascades, nulls
references or removes evidence to make deletion succeed. The database also guards
against concurrently inserted references. No soft deletion is invented.

Village DELETE preserves all Phase 5 dependency checks and additionally rejects
village_sources. Unlink first if policy permits; other dependent records still
block deletion. Audit target references remain generic (type/ID, no target FK),
so successful source, village and association deletion retain their history.
The actor FK is retained without a cascade. Audit is not a reason to delete or
reset historical records or remove Docker volumes.

## Audit content and transaction guarantee

The existing audit_logs table is reused. New records contain:

- actor_user_id from the immutable persisted account ID in the server session;
- entity_type: VILLAGE, SOURCE or VILLAGE_SOURCE;
- entity_id: village ID, source ID or stable association ID;
- action: CREATE, UPDATE, DELETE, LINK or UNLINK;
- change_summary: JSON containing actorUsername (authenticated login-time name),
  changedFields, before and after maps of explicitly selected business values;
- occurred_at from PostgreSQL CURRENT_TIMESTAMP, an instant returned by the API
  as an ISO timestamp with UTC Z. It follows transaction-start timestamp semantics.

Snapshots represent scalar business values as strings/null. Village values are
the mutable VillageResponse fields, excluding ID/timestamps; decimal scales are
canonicalized, so 1.0 and 1.00 do not create a false change. Source values are the
six mutable metadata fields, but **raw URL values are always omitted** from audit
snapshots because metadata URLs can contain signed query tokens. Non-null URLs
appear as `[metadata URL omitted]`; changedFields still identifies URL-only
changes. Association snapshots contain villageId, sourceId and citationDetails.
No passwords/hashes, headers, tokens, cookies, session IDs, authorities or entire
request/security objects are serialized. Ordinary free-text metadata must itself
not contain secrets.

Auditing is explicit in the successful business service path, not duplicated by
controller/aspect/listener interception. AuditService requires an already active
transaction (MANDATORY), joins it, and flushes audit persistence. It never logs
after commit or asynchronously. A business failure leaves no successful-change
event. An audit insert/flush failure rolls back the business mutation, and a
deferred commit-time failure rolls back both. IDs/sequences may have gaps after
rollback; they are not proof of a successful operation.

Village/source updates lock the target row to capture ordered before/after
transitions. Provenance uses the village-first lock order. A no-op PUT does not
write an audit event; no-op village PUT also leaves updated_at unchanged.
Duplicate links and absent repeated unlinks emit no additional events. Failed
validation, denial or dependency conflicts emit no successful-change event.
Failed-login/security-attempt logging is a separate, unimplemented feature.

The session principal now carries its persisted account ID. Attribution never
uses a request actor ID or resolves a possibly reused username to another account.
Login/session/CSRF mechanisms and profile response fields are unchanged. Roles
remain login-time snapshots as before. Provisioning does not invoke these audited
business services and remains disabled by default; no background actor fallback
is invented. Future background writes need an explicit supported system identity.

Audit history is application read-only through this API, **not cryptographically
tamper-proof** and not protected from a privileged database operator. Existing
legacy unstructured summaries remain stored; the read API returns their metadata
with changes=null instead of failing or exposing arbitrary unstructured content.

## Restricted audit API

GET `/api/v1/audit-logs` accepts entityType (the three values above), entityId,
actorUserId (positive IDs), action (the five values above), from and to (ISO offset
timestamps, inclusive), page, size, sort and direction. A reversed time range is
400. Default ordering is occurredAt desc, with id in the same direction as a
unique tie-breaker. Allowed sorts: id, occurredAt, actorUserId, entityType,
entityId, action. Pagination defaults/limits match sources (0, 20, max 100, int
offset limit). Filtering happens in the database. No matches is 200 empty content.

AuditPageResponse has the same page metadata keys as SourcePageResponse. Each
content item contains id, actorUserId, entityType, entityId, action, occurredAt,
and changes. Example item (IDs are illustrative):

```json
{"id":900,"actorUserId":10,"entityType":"VILLAGE_SOURCE","entityId":456,"action":"UPDATE","occurredAt":"2026-10-20T12:00:00Z","changes":{"actorUsername":"synthetic-admin","changedFields":["citationDetails"],"before":{"villageId":"789","sourceId":"123","citationDetails":"Synthetic page 10"},"after":{"villageId":"789","sourceId":"123","citationDetails":"Synthetic page 11"}}}
```

## Module boundaries and setup

Dependency direction is village -> source/audit/governorate, source -> audit,
audit -> user.CurrentActor. Audit knows no village/source repositories. The
village-owned association stores scalar IDs and resolves source DTOs through a
SourceService port. Shared ConstraintFailures reuses the existing strict
SQLSTATE/constraint-name classification. No second source mapping, authentication
mechanism or competing security chain is introduced.

V2__village_sources.sql is the only new migration. Its source_id index supports
source-side FK/reference checks; the unique pair index already covers village-side
lookup. No measured performance claim or audit/search index proliferation is made.
Flyway applies V2 on the next explicitly requested application startup after a
manual rebuild. It has **not** been applied to development by these tests.
V1 and existing rows remain unchanged. No new runtime secret or dependency is needed.

Keep QARYATI_DB_URL/USERNAME/PASSWORD for runtime configuration. Docker uses
postgres:5432; host execution uses jdbc:postgresql://localhost:5433/qaryati.
Provisioning/cookie flags keep their existing defaults; HTTPS requires Secure
cookies. The entire test suite now uses disposable PostgreSQL, including the two
original repository tests, so running tests needs no development DB credentials
and cannot apply a new migration to development.

## Exact manual Apidog scenario (not executed automatically)

1. Use an existing ADMINISTRATOR local test account. If none exists, follow safe
   opt-in provisioning in authentication.md with a **new unused username**, an
   environment-supplied password and QARYATI_PROVISION_ROLE=ADMINISTRATOR for one
   startup. It cannot promote or reset an existing contributor. Disable provisioning
   and remove its secret afterward. Do not edit roles/rows by hand.
2. When ready, manually run `docker compose up -d --build app` with the existing
   runtime DB password supplied. This startup applies V2; never use down -v or a
   database reset. Set Apidog baseUrl=http://localhost:8080 and retain its cookie
   jar for one consistent host. No Basic/Bearer configuration is needed.
3. GET `/api/v1/auth/csrf`, retain JSESSIONID and its token. POST
   `/api/v1/auth/login` as form-urlencoded username/password with X-CSRF-TOKEN:
   200. GET `/api/v1/auth/me`: confirm username/ADMINISTRATOR. Refresh CSRF after
   login and use that cookie/header on every following write.
4. POST `/api/v1/sources` with the complete synthetic SourceRequest above:
   201 + Location. Save the returned sourceId. GET that source ID: 200.
5. POST `/api/v1/villages` with
   `{"nameAr":"قرية اختبار اصطناعية P6-DEMO","nameEn":"Synthetic village P6-DEMO"}`:
   201 + Location. Save villageId.
6. PUT `/api/v1/villages/{{villageId}}/sources/{{sourceId}}` with
   `{"citationDetails":"Synthetic page 10"}`: 201 + Location. Save associationId.
   Repeat identically: 200 with the same ID and no additional LINK event. GET the
   village's sources: 200 association array with nested source metadata.
7. PUT the association with `{"citationDetails":"Synthetic page 11"}`: 200.
   PUT `/api/v1/sources/{{sourceId}}` with the complete original source JSON,
   changing title to Synthetic source P6-DEMO updated: 200. Optional omitted source
   fields would be cleared. PUT the village with
   `{"nameAr":"قرية اختبار اصطناعية P6-DEMO updated","nameEn":"Synthetic village P6-DEMO updated"}`:
   200; this is also replacement semantics.
8. GET `/api/v1/audit-logs?entityType=SOURCE&entityId={{sourceId}}` and the equivalent
   VILLAGE/villageId or VILLAGE_SOURCE/associationId filter. Expect 200, matching
   CREATE/UPDATE/LINK events, selected before/after values, actorUserId and
   changes.actorUsername equal to the authenticated login name. The actor ID
   should be consistent across this account's events. Raw metadata URLs are omitted.
   Filter additionally with actorUserId from an event, action, or an ISO time range
   if desired; use page=0&size=20&sort=occurredAt&direction=desc.
9. DELETE `/api/v1/sources/{{sourceId}}`: 409 while linked; data and audit count
   remain intact. DELETE the linked village likewise returns 409. Do not create
   real dependent population/history records to force a test outcome.
10. DELETE the association: 204. Source and village still exist. Delete **only
    the synthetic** source and village: each 204 if no other dependents were
    added. GET each afterward: 404. Query the saved audit target IDs again:
    history, including UNLINK/DELETE, remains accessible to the administrator.
11. With a separate anonymous jar, source/provenance/audit GETs -> 401. With a
    CONTRIBUTOR or VERIFIER session, those reads -> 403 and mutations with a
    valid freshly acquired CSRF token -> 403. ADMINISTRATOR mutations without
    CSRF -> 403. Audit POST/PUT/DELETE are denied even with administrator/CSRF.
12. Logout with the authenticated session and current CSRF token: 204. Existing
    public village reads continue to work. Do not leave provisioning enabled.

## Requirement sources and test strategy

| Source | Implemented evidence / limits |
| --- | --- |
| requirements.md FR-07 | Source records, village-level provenance, explicit mutation auditing and restricted access; review/conflict workflows deferred |
| requirements.md API-01 | Versioned DTO APIs, validation, statuses, pagination/sorting, ProblemDetail and Apidog instructions |
| requirements.md DATA-01, NFR-01; ADR-002 | ORM, controlled module ports, service transactions, non-cascading FKs and minimal V2 migration |
| requirements.md NFR-02/03 | Trusted actor ID, selected/redacted snapshots, role/CSRF guards and isolated persisted-user tests |
| database.md sections 3.5, 4.4, 7; V1 | Actual source fields/types vocabulary, existing audit columns and atomic change/audit rule |
| authorization.md; Phase 6 explicit fallback instruction | Administrator-only source/provenance changes and audit reads; metadata reads also remain restricted pending an approved public policy |

Use Java 21 and Docker Desktop:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21' # adjust to your installation
.\mvnw.cmd '-Dtest=SourceProvenanceAuditTest,SourceConflictClassificationTest,ProvenanceConflictClassificationTest' test
.\mvnw.cmd test
```

All DB writes/migrations run in Testcontainers, not development. Existing read-only
tests now share a managed disposable PostgreSQL configuration. New fixtures use
synthetic accounts and metadata; real login obtains CSRF/session cookies. Test-only
immediate and deferred PostgreSQL audit rejection triggers verify both flush-time
and commit-time rollback. An outer transaction rollback, all source references,
concurrent linking/reference creation, no-op behavior, stable actor identity and
private reads are exercised. Constraint-classification unit tests distinguish
known keys/SQLSTATEs from unrelated failures. No production endpoints are invented
for tests; no security/Flyway disabling or test skipping is used.

No population/review/external/frontend features, role-management CRUD, automatic
authority refresh, field-level evidence, audit retention/archival, cryptographic
tamper evidence, public-source sharing policy or background system actors are
implemented. Privileged database changes can bypass application auditing; existing
historical mutations are not retroactively reconstructed.

## Executed verification (2026-10-20)

Java 21 and the Maven Wrapper were used. Docker was initially unavailable; starting
Docker Desktop resolved that environment blocker before the baseline ran.

| Command | Actual result |
| --- | --- |
| `.\mvnw.cmd -o test` before implementation | 118 passed, zero failures/errors/skips |
| `.\mvnw.cmd -o '-Dtest=ApiExceptionHandlerTest,MethodAuthorizationTest,VillageConstraintClassificationTest' test` | 31 passed |
| `.\mvnw.cmd -o '-Dtest=SourceProvenanceAuditTest' test` at the initial integration checkpoint | 48 passed |
| `.\mvnw.cmd -o test` after all production/test changes | 179 passed, zero failures/errors/skips (118 existing + 61 new) |
| `git diff --check` | Passed |
| Read-only development Flyway version query | Still V1; V2 was tested only in disposable databases |

The final suite includes 51 provenance/audit integration cases and 10 new conflict
classification unit cases. Local Maven logs are ignored under target/. No tests
were skipped and no demonstration data or audit rejection triggers were installed
in development. The Apidog scenario above remains manual, unexecuted instructions.
No commit, push, branch switch, PR, migration to development or deployment was made.

## Changed-file manifest

Added files:
- `docs/adr/ADR-004-transactional-provenance-auditing.md`
- `docs/sources-provenance-audit.md`
- `src/main/java/com/qaryati/audit/AuditChange.java`
- `src/main/java/com/qaryati/audit/AuditController.java`
- `src/main/java/com/qaryati/audit/AuditLog.java`
- `src/main/java/com/qaryati/audit/AuditPageResponse.java`
- `src/main/java/com/qaryati/audit/AuditRepository.java`
- `src/main/java/com/qaryati/audit/AuditResponse.java`
- `src/main/java/com/qaryati/audit/AuditSearch.java`
- `src/main/java/com/qaryati/audit/AuditService.java`
- `src/main/java/com/qaryati/shared/ConstraintFailures.java`
- `src/main/java/com/qaryati/shared/DataConflictException.java`
- `src/main/java/com/qaryati/source/HttpSourceUrl.java`
- `src/main/java/com/qaryati/source/Source.java`
- `src/main/java/com/qaryati/source/SourceController.java`
- `src/main/java/com/qaryati/source/SourcePageResponse.java`
- `src/main/java/com/qaryati/source/SourceRepository.java`
- `src/main/java/com/qaryati/source/SourceRequest.java`
- `src/main/java/com/qaryati/source/SourceResponse.java`
- `src/main/java/com/qaryati/source/SourceSearch.java`
- `src/main/java/com/qaryati/source/SourceService.java`
- `src/main/java/com/qaryati/user/AccountPrincipal.java`
- `src/main/java/com/qaryati/user/CurrentActor.java`
- `src/main/java/com/qaryati/village/VillageSource.java`
- `src/main/java/com/qaryati/village/VillageSourceController.java`
- `src/main/java/com/qaryati/village/VillageSourceRepository.java`
- `src/main/java/com/qaryati/village/VillageSourceRequest.java`
- `src/main/java/com/qaryati/village/VillageSourceResponse.java`
- `src/main/java/com/qaryati/village/VillageSourceService.java`
- `src/main/resources/db/migration/V2__village_sources.sql`
- `src/test/java/com/qaryati/PostgresTestConfiguration.java`
- `src/test/java/com/qaryati/source/SourceConflictClassificationTest.java`
- `src/test/java/com/qaryati/source/SourceProvenanceAuditTest.java`
- `src/test/java/com/qaryati/village/ProvenanceConflictClassificationTest.java`

Modified files:
- `README.md`
- `docs/api-errors.md`
- `docs/architecture.md`
- `docs/authentication.md`
- `docs/authorization.md`
- `docs/database.md`
- `docs/villages.md`
- `src/main/java/com/qaryati/config/ApiExceptionHandler.java`
- `src/main/java/com/qaryati/config/SecurityConfig.java`
- `src/main/java/com/qaryati/user/DatabaseUserDetailsService.java`
- `src/main/java/com/qaryati/user/UserAccount.java`
- `src/main/java/com/qaryati/village/VillageDependencyException.java`
- `src/main/java/com/qaryati/village/VillageRepository.java`
- `src/main/java/com/qaryati/village/VillageResponse.java`
- `src/main/java/com/qaryati/village/VillageService.java`
- `src/test/java/com/qaryati/governorate/GovernorateRepositoryTest.java`
- `src/test/java/com/qaryati/village/VillageConstraintClassificationTest.java`
- `src/test/java/com/qaryati/village/VillageRepositoryTest.java`

