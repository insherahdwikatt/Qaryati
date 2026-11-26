# Phase 5: village management and search

This implements core village identity/geography, public details and search, and
authorized writes. Examples below are **synthetic test data**, not factual
information about a Palestinian village. Nothing is seeded into development data.

## Routes and compatibility

| Method/path | Success | Permission |
| --- | --- | --- |
| GET `/api/v1/villages` | 200 pagination DTO (page, size, sort, direction) | Public |
| GET `/api/v1/villages/search` | 200 explicit pagination DTO | Public |
| GET `/api/v1/villages/{id}` | 200 VillageResponse | Public |
| POST `/api/v1/villages` | 201 VillageResponse, Location header | ADMINISTRATOR + CSRF |
| PUT `/api/v1/villages/{id}` | 200 VillageResponse | ADMINISTRATOR + CSRF |
| DELETE `/api/v1/villages/{id}` | 204, no body | ADMINISTRATOR + CSRF |

The collection route returns the same `VillagePageResponse` envelope as `/search`
(changed from a plain JSON array on 2026-11-26). It accepts only `page`, `size`,
`sort` and `direction`, with the same defaults, bounds and allowlist as `/search`
below; it does not filter, and unrelated query parameters such as `q` are ignored.
Use `/search` for filtering by name or governorate. The literal `/search` mapping is
selected before the ID mapping. No PATCH route is introduced. Existing governorate
GET behavior remains unchanged; no governorate CRUD is added.

Invalid IDs/types/fields/search options return 400 ProblemDetail. A missing
village or governorate **referenced by a write** returns the same safe 404 contract:

```json
{"type":"about:blank","title":"Not Found","status":404,"detail":"The requested resource was not found.","instance":"/api/v1/villages/123"}
```

Only identified village dependency FK violations return 409. Unknown persistence
failures still return sanitized 500, not an invented conflict. Anonymous writes
with valid CSRF return 401; authenticated users without ADMINISTRATOR return 403.
Missing/invalid CSRF can return 403 before authorization or validation. Existing
login/logout, cookies, token rotation and ProblemDetail handlers are retained.

## Request and response

POST and PUT share VillageRequest. This is **PUT replacement**, not a partial
update: every mutable field is assigned from the request. Omitted or explicitly
null optional fields clear old values; nameAr is required every time. The ID,
creation timestamp and internal update timestamp are not client-writable.
Creation uses the database timestamp defaults; replacement updates updated_at.

| Field | Required | Validation/source |
| --- | --- | --- |
| nameAr | Yes | Nonblank; V1 name_ar NOT NULL/nonblank check and documented identity rules |
| governorateId | No | Positive generated ID; when supplied, governorate must exist; V1 nullable FK |
| nameEn | No | String or null |
| nameOrigin | No | String or null |
| localAffiliation | No | String or null |
| locationDescription | No | String or null |
| latitude | No | Decimal -90 through 90 inclusive; V1 constraint |
| longitude | No | Decimal -180 through 180 inclusive; V1 constraint |
| elevationM | No | Decimal or null; no nonnegative rule exists in the schema |
| landAreaKm2 | No | Decimal strictly greater than zero if present; V1 constraint |

All strings and Arabic/English text are preserved as supplied; village text is
not silently trimmed, transliterated or normalized. Whitespace-only nameAr is
rejected. V1 uses unbounded VARCHAR/TEXT, so no arbitrary string-length cap is
added. No precision/scale rounding or truncation is introduced. Village names
are **not globally unique**: the same Arabic/English name may be stored on
different IDs. The unique alternative-name constraint belongs to a deferred
feature and is not applied to village identity.

Unknown JSON fields (including id, roles, verificationStatus, createdAt and
updatedAt) are rejected with 400 rather than bound to entities. Malformed JSON
and invalid field values use the established ProblemDetail validation format.
Responses use VillageResponse, never a village/governorate entity graph.

Complete synthetic request example (governorateId may be omitted or null; use an
existing ID from GET `/api/v1/governorates` if assigning an affiliation):

```json
{
  "nameAr":"قرية اختبار اصطناعية P5-DEMO",
  "nameEn":"Synthetic village P5-DEMO",
  "governorateId":null,
  "nameOrigin":"Synthetic test origin",
  "localAffiliation":"Synthetic test affiliation",
  "locationDescription":"Synthetic example, not real geographic data",
  "latitude":31.5,
  "longitude":35.25,
  "elevationM":-10,
  "landAreaKm2":1.25
}
```

The response has these same fields plus the generated `id`. For example, if the
server returns id 123, creation includes `Location: http://localhost:8080/api/v1/villages/123`.
Do not assume IDs are fixed; save the actual response ID for subsequent requests.

## Search and pagination

GET `/api/v1/villages/search` accepts:

| Parameter | Default | Rules |
| --- | --- | --- |
| q | No name filter | Case-insensitive contains search across nameAr OR nameEn only; leading/trailing search whitespace stripped; blank means no name filter |
| governorateId | No affiliation filter | Positive ID, combined with q using AND; an unknown filter ID produces an empty result, not a missing-reference error |
| page | 0 | Zero-based integer, minimum 0 |
| size | 20 | Integer 1–100; implementation API bound, not an instructor-mandated value |
| sort | id | Exact allowlist: id, nameAr, nameEn |
| direction | asc | Exact lowercase asc or desc |

The JPA offset must fit a signed int (`page * size <= 2147483647`); larger
offsets return 400. Non-numeric/overflowing IDs, page/size inputs, negative page,
size outside 1–100, invalid sort fields or invalid directions return 400.
Null/empty numeric binding defaults are treated like omitted pagination values.

Search is implemented with JPA Specifications and bound values, not SQL string
concatenation or in-memory filtering. `%`, `_` and backslash are escaped and
treated **literally**, not as client-defined LIKE patterns. Case folding uses
database lower() with a Locale.ROOT-folded input; there is no accent, Arabic
spelling/diacritic or transliteration normalization. Alternative-name and neighbor
tables are not searched. Blank q with a governorate still applies the filter.

Sorting and paging happen in PostgreSQL. For name sorting, ascending id is always
the unique secondary tie-breaker, even when the primary direction is desc.
Sorting by id uses only its requested direction. PostgreSQL's normal null order
applies to optional nameEn: nulls last ascending, first descending. Stable ordering
prevents arbitrary ties, but offset pages are not a snapshot across concurrent
inserts/deletes. Text ordering follows the configured database collation.

Example: `/api/v1/villages/search?q=P5-DEMO&page=0&size=20&sort=nameAr&direction=asc`
returns a DTO shaped like this (illustrative content shortened here):

```json
{
  "content":[{"id":123,"governorateId":null,"nameAr":"قرية اختبار اصطناعية P5-DEMO","nameEn":"Synthetic village P5-DEMO","nameOrigin":null,"localAffiliation":null,"locationDescription":null,"latitude":null,"longitude":null,"elevationM":null,"landAreaKm2":null}],
  "page":0,"size":20,"totalElements":1,"totalPages":1,
  "first":true,"last":true,"sort":"nameAr","direction":"asc"
}
```

No matches returns 200 with empty content, totalElements=0 and totalPages=0.
An out-of-range page returns empty content while preserving the real totals.
An empty collection returns 200 with empty `content`, never 404.

### Name suggestions (native SQL)

GET `/api/v1/villages/suggest?q=...&limit=10` is a public autocomplete over the
primary Arabic/English names **and** alternative names in `village_names`. It returns
an array of `{id, governorateId, nameAr, nameEn, matchedName, alternativeName}`; each
village appears once, with the best matching name (prefix matches before substring
matches, primary names before alternatives). `q` is required (1–100 characters after
validation, matched literally, case-insensitively with `ILIKE`); `limit` is 1–20,
default 10. It is implemented by the native query `VillageRepository.suggestByAnyName`,
which uses a `JOIN LATERAL` ranking subquery that JPQL cannot express; see
[database.md](database.md#9-native-sql-queries).

## Write policy and enforcement

Draft use cases list contributors/verifiers/admins as proposed actors, but
docs/authorization.md explicitly leaves final operation grants open. Following
the Phase 5 instruction for unspecified write policy, create/replace/delete are
**ADMINISTRATOR-only as an implementation fallback requiring team confirmation**.
This is not an instructor requirement or a claimed approved business permission.
CONTRIBUTOR, VERIFIER and roleless accounts cannot perform these writes; no role
hierarchy or blanket administrator bypass is added. Other unmatched routes remain
denied. Multiple roles permit a village write only if ADMINISTRATOR is present.

The exact request method/path rules in SecurityConfig and the three existing
VillageService write entry points use the same hasRole('ADMINISTRATOR') check.
DatabaseUserDetailsService maps persisted ADMINISTRATOR to ROLE_ADMINISTRATOR.
Method checks run on the Spring-managed service proxy, so a different controller
cannot bypass them. Governorate references resolve through GovernorateService,
not through a cross-module repository. No ownership field or approved ownership
policy exists, so creator/self-review checks are not invented. Session authorities
remain snapshots until re-login; no immediate revocation is claimed.

## Safe deletion and transactions

There is no approved soft-delete policy or archive column. DELETE physically
removes only a village with no relational dependents, returning 204. It never
cascades or rewrites children. V1 foreign keys reject deletion if any of these
exist: village_names; village_neighbors in either direction; population_records;
history_entries; heritage_items; economic_activities; facilities. Phase 6 also
blocks village_sources through V2; unlink those associations explicitly first.

Delete and flush run inside the service transaction. There is no racy preliminary
“no children” check. PostgreSQL FK enforcement is the authoritative final check,
including concurrent dependency insertion. Only SQLSTATE 23503 with one of those
nine actual FK names (eight from V1 and the V2 association) maps to 409. The village and children remain intact after
rollback. The response is:

```json
{"type":"about:blank","title":"Conflict","status":409,"detail":"The village has dependent records and cannot be deleted.","instance":"/api/v1/villages/123"}
```

Create and PUT also flush inside their transaction. A governorate missing at
lookup, or removed before persistence triggers its identified FK, maps to 404.
Other database errors are not automatically reclassified. The ordinary persistence
path uses JPA; native SQL appears only in isolated test fixtures for unimplemented
dependent models. Phase 6 records same-transaction CREATE/UPDATE/DELETE history
and retains it after deletion, using V1's generic target references without a
target FK. No audit records are deleted. See [Source/provenance/audit](sources-provenance-audit.md).

V1 is unchanged. Phase 5 needed no new index/migration; Phase 6 adds only V2 for
source associations. No substring-search performance improvement is claimed.
Phase 6 now locks village update/delete rows to capture consistent audit states.
No optimistic version/ETag is added; serialized authorized replacements still
apply the caller's complete replacement representation.

## Exact local account and Apidog walkthrough

These steps are manual instructions, not automatic development-data insertion.
Use a unique marker instead of P5-DEMO if running repeatedly.

1. Obtain an authorized local account through [safe provisioning](authentication.md).
   Because the existing contributor cannot be silently promoted, choose a **new**
   unused username (for example synthetic-village-admin). Set
   QARYATI_PROVISION_ENABLED=true, QARYATI_PROVISION_USERNAME, an environment-supplied
   secret QARYATI_PROVISION_PASSWORD and QARYATI_PROVISION_ROLE=ADMINISTRATOR for
   one startup. Use the guide's Get-Credential prompt, not a committed password.
   If the username already exists, provisioning leaves its password/roles alone;
   choose a new username rather than editing rows.
2. Supply the existing QARYATI_DB_PASSWORD, and manually rebuild/start with
   `docker compose up -d --build app`. Compose already uses postgres:5432 with
   username/database qaryati. For host startup, set QARYATI_DB_URL to
   jdbc:postgresql://localhost:5433/qaryati and QARYATI_DB_USERNAME=qaryati. Keep
   Java 21 configured. Phase 6 startup additionally applies V2 for provenance.
3. Disable provisioning again and remove its secret; recreate the app without
   those one-time credentials as described in the authentication guide. Existing
   accounts are never changed by this phase. Keep Secure cookies false only for
   local HTTP; use QARYATI_SESSION_COOKIE_SECURE=true with deployed HTTPS.
4. In Apidog set baseUrl=http://localhost:8080, enable the cookie jar, and use no
   Basic/Bearer authorization. GET `{{baseUrl}}/api/v1/auth/csrf`: 200. Store the
   returned token and keep its JSESSIONID cookie.
5. POST `/api/v1/auth/login` with form-urlencoded username/password and
   X-CSRF-TOKEN set to the token: 200 with ADMINISTRATOR in roles. Keep the updated
   session cookie. GET `/api/v1/auth/csrf` again and replace the token, since login
   rotates CSRF state. Use that cookie/header on **every** following write.
6. POST `/api/v1/villages`, Content-Type application/json, with the complete
   synthetic JSON above: 201, Location and response DTO. Save its actual id as
   villageId. GET `/api/v1/villages/{{villageId}}`: 200, same saved values.
7. PUT `/api/v1/villages/{{villageId}}` with:

   ```json
   {"nameAr":"قرية اختبار اصطناعية P5-DEMO updated","nameEn":"Synthetic village P5-DEMO updated"}
   ```

   Expect 200. governorateId, coordinates, origin, affiliation, description,
   elevation and area are now null, demonstrating replacement semantics.
8. GET `/api/v1/villages/search?q=P5-DEMO&page=0&size=20&sort=nameAr&direction=asc`:
   200, content containing the created ID and matching metadata. This is public;
   a separate empty cookie jar can retrieve it too. GET `/api/v1/villages` returns
   the same page envelope without filters. To filter, append governorateId only if your village was
   assigned an actual existing governorate (the PUT above cleared it).
9. DELETE `/api/v1/villages/{{villageId}}` with cookie/token: 204 if no children
   were added. GET the ID afterward: 404. If existing data has dependents, DELETE
   returns 409; do not delete or create related evidence in development merely
   to force a result. All dependency cases are covered in isolated tests.
10. Negative checks: size=101 or sort=unknown -> 400; supplied nonexistent
    governorate ID on a valid write -> 404. Log in with an existing CONTRIBUTOR or
    VERIFIER in a separate cookie jar, refresh its CSRF token, then send a valid
    village write -> 403 with no mutation. Anonymous write with a valid anonymous
    CSRF token -> 401. ADMINISTRATOR write without CSRF -> 403. Refresh tokens
    after each login; CSRF denial alone is not proof of role authorization.
11. POST `/api/v1/auth/logout` with the fresh authenticated token/cookie: 204.
    Subsequent `/api/v1/auth/me` -> 401. Public village reads remain available.

## Requirements, tests and limits

| Source | Evidence / boundary |
| --- | --- |
| requirements.md FR-01, FR-02; use-cases UC-01/02 | Core identity/geographic DTOs, details, names search, governorate filter and database pagination/sorting; alternative names and composite related-resource details deferred |
| requirements.md API-01 | Versioned routes, validation, stable response DTOs, statuses/Location and manual API examples |
| requirements.md FR-07; authorization.md | Request and service authorization; ADMINISTRATOR fallback is explicitly provisional, not an approved instructor policy; audit/review remain deferred |
| requirements.md DATA-01, NFR-01; ADR-002 | Service transactions, ORM Specifications, FK-preserving deletion and governorate module entry point; no checkbox-only native SQL or schema changes |
| requirements.md NFR-03 | Real-session/persisted-role integration tests and isolated PostgreSQL fixtures |
| V1 migration; database.md village constraints | Nonblank name, nullable governorate, coordinate/area ranges and all dependency FK constraints |

The original instructor specification/rubric is unavailable; full compliance
cannot be independently verified. Requirements documents are not rewritten to
fit this implementation. The core details DTO does not claim to include deferred
population, heritage, neighbor, source or audit data.

With Java 21 and Docker Desktop running:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21' # adjust as needed
.\mvnw.cmd '-Dtest=VillageManagementTest,VillageConstraintClassificationTest' test
```

VillageManagementTest uses a new disposable PostgreSQL container with
@ServiceConnection, Flyway and real security. Fixtures are synthetic and identified
independently, so no development cleanup or truncation is required. They cover
real login, administrator writes, all-role denials with valid CSRF, actual service
proxies, DTO validation, duplicate-name allowance, search/sort/page boundaries,
all eight dependency FKs and an overlapping insert/delete. The small classification
unit suite separately checks strict SQLSTATE/constraint matching and unrelated
failure propagation; it does not claim to simulate a live governorate-removal race.

The complete suite command is `.\mvnw.cmd test`. As of Phase 6, even the original
repository tests use Testcontainers, so no development DB credentials are needed
and new migrations cannot reach development through tests. Provisioning stays
disabled. Never remove development volumes, reset the database or disable
Flyway/security to run tests.

Verification on 2026-10-19, Java 21.0.6:

| Actual command | Result |
| --- | --- |
| `.\mvnw.cmd -o test` before edits | 59 passed; 0 failures/errors/skips |
| `.\mvnw.cmd -o '-Dtest=ApiExceptionHandlerTest' test` after implementation | 20 passed |
| `.\mvnw.cmd -o '-Dtest=VillageManagementTest' test` initial focused run | 52 passed before the final three boundary/sort cases were added |
| Final `.\mvnw.cmd -o test` | **118 passed; 0 failures, 0 errors, 0 skipped** |

The final total contains all 59 existing tests, 55 village integration cases and
4 constraint-classification unit tests. Required Docker/JVM access ran outside
the desktop sandbox, with log output captured under ignored target/ and credentials
kept out of command output. No execution blocker remains and no tests failed.
The development-role inspection was read-only; no account/data changes or automatic
application rebuild/deployment were performed. Apidog steps above remain manual,
unexecuted instructions. `git diff --check` passed.

Changed-file manifest:

- Added: shared/ResourceNotFoundException.java; village/VillageDependencyException.java,
  VillageRequest.java, VillageSearchRequest.java and VillagePageResponse.java
  (under src/main/java/com/qaryati); docs/villages.md.
- Updated production files: config/ApiExceptionHandler.java, config/SecurityConfig.java,
  governorate/GovernorateService.java, village/Village.java, VillageRepository.java,
  VillageService.java and VillageController.java under the same Java root.
- Tests: added village/VillageManagementTest.java and VillageConstraintClassificationTest.java;
  updated user/AuthenticationFlowTest.java under src/test/java/com/qaryati to keep
  unmatched-route assertions on genuinely unimplemented paths.
- Updated documentation: README.md, docs/authorization.md, docs/authentication.md,
  docs/api-errors.md and docs/architecture.md. No requirements or migrations changed.

Deferred: final contributor/verifier write grants, ownership/review/conflicting
information policy, population/history/heritage/community APIs,
alternative-name/neighbor CRUD or search, external integration, frontend,
performance measurement, and automatic session authority refresh. No standalone
new architecture ADR is needed for this incremental application-module work.
Phase 6 implements source/provenance APIs and current village auditing separately
in ADR-004; these are no longer deferred. Field-level provenance and auditing
future operations remain distinct later work.
Phase 7 now implements the separate [population API](population.md), including
record evidence/review/conflicts and auditing; population is no longer deferred.
Village CRUD permissions and core response contracts remain unchanged. Population
dependencies, including reviewed/rejected/legacy evidence, block village deletion.
