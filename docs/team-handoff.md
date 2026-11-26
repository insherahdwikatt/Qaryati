# Qaryati team handoff

Reviewed 2026-10-22 on **Raya**, starting from a clean tree. This phase verifies
and documents existing functionality; it does not complete the remaining project
features. No teammates are assigned new work by this document.

The evidence is the current controllers, SecurityConfig, method-secured services,
V1–V3 migrations, existing tests and the repository baseline
([requirements](requirements.md), [use cases](use-cases.md)). The original instructor
specification/rubric is unavailable: compliance against that authoritative source
cannot be verified. Passing tests do not prove complete requirement compliance.

## A. Available functionality and boundaries

| Module | Implemented now | Detailed reference / evidence |
| --- | --- | --- |
| Users/security | Persisted accounts/roles, BCrypt12, server sessions, CSRF, safe profile, opt-in new-account provisioning; route allowlist and method security | [Authentication](authentication.md), [authorization matrix](authorization.md), [SecurityConfig](../src/main/java/com/qaryati/config/SecurityConfig.java), [user package](../src/main/java/com/qaryati/user) |
| Governorates/villages | Public governorate array; public paginated village collection/detail/search; administrator create/replace/delete; dependency-safe deletion | [Village API](villages.md), [VillageController](../src/main/java/com/qaryati/village/VillageController.java), [VillageService](../src/main/java/com/qaryati/village/VillageService.java) |
| Sources/provenance | Administrator source CRUD/search; village-source links/citations; minimal C/V/A source-selection lookup | [Source guide](sources-provenance-audit.md), [SourceController](../src/main/java/com/qaryati/source/SourceController.java), [VillageSourceController](../src/main/java/com/qaryati/village/VillageSourceController.java), [SourceReferenceService](../src/main/java/com/qaryati/source/SourceReferenceService.java) |
| Population | Per-record source, dated claims, ownership, review, correction revisions, approved public history and potential competing evidence | [Population guide](population.md), [PopulationController](../src/main/java/com/qaryati/population/PopulationController.java), [PopulationService](../src/main/java/com/qaryati/population/PopulationService.java), [ADR-005](adr/ADR-005-population-review-and-competing-evidence.md) |
| Audit/errors | Atomic successful-change events; restricted paginated audit reads; safe ProblemDetail | [Audit guide](sources-provenance-audit.md), [AuditService](../src/main/java/com/qaryati/audit/AuditService.java), [error guide](api-errors.md), [ApiExceptionHandler](../src/main/java/com/qaryati/config/ApiExceptionHandler.java) |
| Persistence/runtime | PostgreSQL17, Flyway V1/V2/V3, JPA validation, Compose app/database, disposable DB tests | [Database](database.md), [architecture](architecture.md), [migrations](../src/main/resources/db/migration), [compose.yaml](../compose.yaml) |

The architecture is one modular monolith. Population calls village existence,
limited source-reference, identity and audit service ports. Village owns its source
associations. Services own transactions; controllers handle HTTP. Auditing joins the
business transaction with MANDATORY propagation and flushes; an audit failure at
flush or deferred commit rolls back the business write. Target deletion does not
cascade audit history. Do not introduce a second authentication/audit implementation.
[ADRs 001–005](adr) describe historical decisions and provisional policies.

V1 defines core tables (including schema for not-yet-implemented content); V2 adds
village_sources; V3 extends population review/revision integrity. V3 preserves old
evidence/actors, copies the former status, and marks pre-existing rows
LEGACY_UNREVIEWED/workflow_managed=false without automatic approval or invented
identity. These rows are private and cannot enter the managed review workflow;
reviewers/admins and an existing attributed contributor can inspect them. The real
V2-to-V3 migration test preserves duplicates, null actors and old APPROVED text.
Migration availability in Git is not proof of any teammate's development DB version.

## B. API integration reference

All API paths below start with `/api/v1`; actuator paths are shown in full.
`A` = ADMINISTRATOR, `C` = CONTRIBUTOR, `V` = VERIFIER. Roles are stored in DB and
mapped to ROLE_ authorities. Multiple roles combine grants but never bypass
ownership/self-review restrictions. No blanket administrator bypass exists.

`JSON` means application/json. `page` means content/page/size/totalElements/
totalPages/first/last/sort/direction. Ordinary pages default to page0/size20, maximum
size100; controlled sort/filter options and defaults are in the linked guides.
All listed GETs require no CSRF header; **every POST/PUT/DELETE requires valid CSRF
for the same cookie session**, including login and logout.

| Method/path | Authentication / authorization | Request | Success response | Important errors |
| --- | --- | --- | --- | --- |
| GET /auth/csrf | Public | No body | 200 {headerName,parameterName,token}; retain cookie | Infrastructure failure 500 |
| POST /auth/login | Public login processing | Form-urlencoded username/password; CSRF header (or _csrf) | 200 {username,roles}; updated session cookie | 400 invalid/extra/duplicate form fields or query input; 401 invalid credentials; 403 CSRF; 415 wrong media |
| GET /auth/me | Authenticated, any roles | No body | 200 {username,roles} | 401 |
| POST /auth/logout | Public processing, current session + CSRF | No business body | 204; session invalidated, cookie expired | 403 CSRF |
| GET /governorates | Public | No declared filters | 200 governorate array | 500 on infrastructure failure |
| GET /villages | Public | page, size, sort, direction (no filters) | 200 village page, empty content when none | 400 invalid paging; 500 on infrastructure failure |
| GET /villages/search | Public | q, governorateId, paging/sort query | 200 village page | 400 invalid query |
| GET /villages/{id} | Public | Positive id | 200 VillageResponse | 400 invalid id; 404 missing |
| POST /villages | A | JSON VillageRequest | 201 VillageResponse + Location | 400 invalid fields; 401/403; 404 governorate |
| PUT /villages/{id} | A | JSON complete VillageRequest replacement | 200 VillageResponse | 400; 401/403; 404 village/governorate |
| DELETE /villages/{id} | A | No body | 204 | 400; 401/403; 404; 409 dependent content/links |
| GET /sources | A | q, sourceType, paging/sort query | 200 source page | 400; 401/403 |
| GET /sources/{id} | A | Positive id | 200 SourceResponse | 400; 401/403; 404 |
| POST /sources | A | JSON SourceRequest | 201 SourceResponse + Location | 400; 401/403 |
| PUT /sources/{id} | A | JSON complete SourceRequest replacement | 200 SourceResponse | 400; 401/403; 404 |
| DELETE /sources/{id} | A | No body | 204 | 400; 401/403; 404; 409 references |
| GET /villages/{villageId}/sources | A | Positive villageId | 200 association array with nested source DTOs | 400; 401/403; 404 village |
| PUT /villages/{villageId}/sources/{sourceId} | A | JSON {citationDetails}, nullable/optional citation | 201 + Location for new link; 200 existing replacement | 400; 401/403; 404 either resource; identified concurrency 409 |
| DELETE /villages/{villageId}/sources/{sourceId} | A | No body | 204; absent link also204 if both resources exist | 400; 401/403; 404 missing village/source |
| GET /source-references | C/V/A | q (title only), sourceType, paging/sort | 200 page of {id,title,sourceType,publicationDate} | 400; 401/403 |
| GET /villages/{villageId}/population-records | Public route; visibility below | year, sourceId, status, paging/sort query | 200 page of visible public/private DTOs | 400 invalid query/id; 404 village |
| GET /villages/{villageId}/population-records/{recordId} | Public route; visibility below | Positive nested IDs | 200 visible population DTO | 400; 404 hidden/missing/wrong village |
| GET /villages/{villageId}/population-records/{recordId}/conflicts | Public route; visibility on anchor and candidates | Population filters/paging | 200 {anchorId,assessment,comparisonBasis,alternatives:page} | 400; 404 hidden/missing/wrong-village anchor |
| POST /villages/{villageId}/population-records | C/A | JSON PopulationRequest | 201 private DTO/version0/PENDING + Location | 400; 401/403; 404 source/village; duplicate409 |
| PUT /villages/{villageId}/population-records/{recordId} | C/A, own PENDING only | JSON {expectedVersion,claim:complete PopulationRequest} | 200 private DTO/current version | 400; 401/403; 404 nested; stale/state/duplicate409 |
| POST /villages/{villageId}/population-records/{recordId}/review | V/A, other user's managed PENDING only | JSON {expectedVersion,decision,reason}; APPROVE/REJECT | 200 private DTO/new version/reviewer/time | 400, including blank rejection reason; 401/403, including self-review; 404; stale/state409 |
| POST /villages/{villageId}/population-records/{recordId}/corrections | C/A, own reviewed managed claim without successor | JSON {expectedVersion,populationValue,citationDetails,notes} | 201 new pending revision/version0 + Location | 400; 401/403; 404; stale/state/successor/no-change409 |
| GET /audit-logs | A | entityType, entityId, actorUserId, action, from/to, paging/sort | 200 audit page with selected changes | 400; 401/403 |
| GET /actuator/health | Authenticated | No body | 200 health JSON when healthy | 401; health failure may503 |
| GET /actuator/info | Authenticated | No body | 200 info JSON, possibly {} | 401 |

The detailed payload/validation contracts are [VillageRequest](../src/main/java/com/qaryati/village/VillageRequest.java),
[SourceRequest](../src/main/java/com/qaryati/source/SourceRequest.java), and
[PopulationRequest](../src/main/java/com/qaryati/population/PopulationRequest.java),
with examples in [villages](villages.md), [sources](sources-provenance-audit.md),
and [population](population.md). Unknown/privileged business JSON fields are rejected.
Login accepts username/password and optional _csrf, not roles or JSON credentials;
passwords must be 1..72 UTF-8 bytes. Usernames are trimmed and case-sensitive.

Errors are application/problem+json with type/title/status/detail/instance, and
safe validation errors where applicable. Do not depend on exact English messages.
CSRF runs before authorization: an anonymous unsafe request without valid CSRF
can return403; with valid CSRF, protected anonymous writes return401. Authenticated
denials return403. Hidden population records return404. Unmatched paths/methods
are denied (401/403), so not every unknown route yields MVC404/405. HEAD/OPTIONS
are not implicitly granted by GET. Unclassified DB/audit failures remain safe500;
only known constraint names plus matching SQLSTATE are classified as conflicts.

## C. Session and CSRF integration

1. Keep one cookie jar per actor and one consistent host name. GET /api/v1/auth/csrf
   and retain JSESSIONID plus response token/headerName. Cookie is HttpOnly; clients
   should let the browser/API cookie jar manage it.
2. POST /api/v1/auth/login with application/x-www-form-urlencoded username/password
   and X-CSRF-TOKEN from that same session. Do not put credentials in query strings,
   URLs, shared exports or JSON. Login returns a safe profile, not a Bearer token.
3. Accept the updated session cookie (session fixation protection) and GET csrf again
   with it. Login rotates CSRF state; discard the pre-login token.
4. Send the authenticated cookie on reads/writes, and the refreshed CSRF header on
   each unsafe method. Use GET /auth/me to confirm the intended account/roles.
5. POST /auth/logout with current cookie and CSRF ->204. The session is invalidated
   and cookie expired. Acquire a fresh anonymous token/cookie before logging in again.
6. Sessions have a configured 30-minute idle timeout and are in process memory;
   restart loses authentication. On protected401, reauthenticate and refresh CSRF.
   Do not automatically retry a business write without checking its prior result.
   A403 can mean role/ownership/self-review denial or stale/missing CSRF; refreshing
   a token does not grant an operation the role does not possess.
7. Authorities/enabled status are snapshots from login. Existing administrative
   changes outside this API do not refresh/revoke current sessions immediately;
   re-login is necessary to obtain changed roles. There is no role-admin API here.

Cookie settings are HttpOnly, SameSite=Lax and configurable Secure (false for local
HTTP; HTTPS environments need Secure=true). No permissive CORS or cross-origin
credential policy is configured. This review does not change those settings.

## D. Frontend integration notes

- GET /villages and /villages/search both return pages (only /search filters). Sources and population
  lists are pages; village-source links are an array; conflicts wrap their page under
  alternatives. Do not assume one list envelope for all endpoints.
- Village/source PUT and population PUT claim replace all mutable fields: omitted
  optional fields clear them. Population wraps the complete claim with expectedVersion.
  Association PUT replaces citation only ({} clears it); identical links return200.
- A meaningful population edit/review increments version. Submit the latest private
  DTO version; handle409 by retrieving and presenting current state, not blindly
  retrying stale edits. No-op pending PUT retains version/time/audit. Village/source
  writes do not have the population expectedVersion contract.
- Anonymous/roleless population reads return only managed APPROVED claims. Contributors
  additionally see their own; V/A inspect all. Public and private DTOs intentionally
  differ. Public DTOs omit version/submitter/reviewer/time/reason/private notes and
  audit information. Own/reviewer private DTOs include these fields. Visibility applies
  before SQL counts/pagination, including status filters and conflict alternatives.
  Hidden detail/anchor is404. Private responses must not be reused for an anonymous view.
- A C account submits/edits its own PENDING claims; V reviews other users. A alone
  may create and review others but cannot review itself or edit someone else's claim.
  Separate local sessions are required to exercise the review workflow. Review reasons
  are private; rejection needs nonblank reason. Reviewing an already reviewed claim409.
- Reviewed evidence is immutable. Corrections create PENDING successors with fresh
  version0 and the same source/observation/context. Original versions/values/reviews
  remain intact. A reviewed record allows one successor; further corrections target
  that reviewed successor. Approved history can contain several revisions; there is
  no automatic canonical replacement. A hidden rejected predecessor's ID is omitted
  from public lineage. There is no population DELETE/withdrawal API.
- Each claim needs an existing sourceId; a village-source link does not confer evidence
  on all population records. Use /source-references for citation selection; C/V do not
  gain full source metadata/CRUD. Public approved evidence publishes only its limited
  source reference and record-specific citation/context. Source URLs are metadata,
  never fetched; those URLs and source author/citation are not in the minimal lookup.
- Potential disagreements require different source/count, same village/year/exact date
  or annual precision, and matching explicit comparison context. Different years or
  boundaries/measures are not automatically conflicts. Context remains a human assertion;
  matching text is not an equivalence proof. Show approved alternatives, not a derived
  winner or average. Read the [comparison rules](population.md) before building a chart.
- Deleting referenced sources/villages returns409. Unlinking a village-source pair does
  not remove a population source FK. Rejected/legacy records still preserve dependencies.
  Audit history survives target deletion. Do not invent cascading cleanup flows.
- Population accepts signed BIGINT counts up to Long.MAX_VALUE. JSON numeric IDs/counts/
  versions can exceed JavaScript's exact integer range. The team must choose a lossless
  client strategy; a server-wide string representation would be a separate contract
  decision, not an implemented change. Do not silently round evidence.
- Population future observations are rejected; source publication dates may be future.
  Year/date consistency, BCE numbering, no arbitrary year lower bound, context length
  and controlled sort values are in [population.md](population.md). Do not apply one
  global date rule to all resources.

Origin/hosting topology, credentialed cross-origin requests, required HEAD/OPTIONS,
cookie deployment settings and any broader permissions must be agreed before frontend
integration. No frontend, CORS, cookie or authentication accommodation is implemented
by this handoff. Serving UI assets, Swagger UI and registration must not be assumed.

## E. Local setup (instructions; not performed against development here)

Run commands from the repository root, C:\Users\DELL\IdeaProjects\Qaryati in this checkout.
Java21 is required for Maven host execution; Docker Desktop must be running for Compose
and Testcontainers. Existing build pins Spring Boot4.1.1 and PostgreSQL17. Verify your
own environment rather than relying on a previous phase's local runtime state.

Supply the existing local QARYATI_DB_PASSWORD privately. On first setup only, create
an untracked .env from .env.example and replace its placeholder. Never overwrite an
existing secret file or paste actual credentials into docs, shared Apidog exports,
screenshots or logs. A private PowerShell prompt can set the current process secret:

```powershell
$localDbCredential = Get-Credential -UserName 'qaryati' -Message 'Existing local PostgreSQL credential'
$env:QARYATI_DB_PASSWORD = $localDbCredential.GetNetworkCredential().Password
$localDbCredential = $null
# Run these startup commands only when intentionally starting your local app:
docker compose up -d --build
docker compose ps
docker compose logs --tail 100 app
```

App: http://localhost:8080. Host PostgreSQL: localhost:5433. Docker service address:
postgres:5432, DB qaryati. Compose supplies its internal URL/username. For a **host**
Spring run, explicitly set QARYATI_DB_URL=jdbc:postgresql://localhost:5433/qaryati,
QARYATI_DB_USERNAME=qaryati and the existing password, then `.\mvnw.cmd spring-boot:run`.
The application.yaml URL fallback is localhost:5432, not the Compose host port.
Avoid running host and container apps on port8080 simultaneously.

Normal app startup automatically runs pending Flyway migrations and JPA validation.
This is not a read-only startup check. Review V3's legacy policy before starting
against a shared database. This Phase 8 task does not execute app startup, build,
provisioning or migration against development. Tests use separate disposable DBs.
Inspect logs locally for Flyway validation/errors, but redact secrets before sharing.
Changing .env alone does not change an existing database-volume password. Do not reset
the database, delete volumes, use SQL cleanup or weaken FKs to make a scenario pass.
`docker compose stop` stops services while retaining data.

For safe optional provisioning, follow [authentication.md](authentication.md): choose
a **new unused** local username, set QARYATI_PROVISION_ENABLED=true, selected role
CONTRIBUTOR/VERIFIER/ADMINISTRATOR and a private environment-supplied password for one
startup. Password is subject to the existing 1..72 UTF-8-byte rule. A credential prompt
can populate QARYATI_PROVISION_USERNAME/PASSWORD without printing them. An existing
username is never promoted, reset or modified. Provision separate contributor/reviewer
accounts, and admin if needed; provision them before obtaining the test sessions.
After each one-time setup remove QARYATI_PROVISION_PASSWORD and set ENABLED=false;
restart/recreate the app without that secret so it is not retained in container env.
The account remains persisted. Default provisioning is disabled. Do not modify roles
or existing accounts as a shortcut. These are teammate-run instructions, not actions
executed in this review.

## F. Short manual checklist — not executed in Phase 8

Use a deliberately separate disposable local environment for a repeatable demo,
or retain the named synthetic fixtures in your chosen environment. Use separate
admin/contributor/reviewer/anonymous cookie jars and the session sequence above.
The detailed [population walkthrough](population.md) and [source walkthrough](sources-provenance-audit.md)
include complete bodies; the essentials below do not require real village evidence.

1. As admin POST /villages with `{"nameAr":"قرية اختبار اصطناعية P8","nameEn":"Synthetic P8 village"}`
   ->201/Location; save villageId. POST /sources twice with
   `{"title":"Synthetic P8 A","sourceType":"report"}` and the same body with title
   Synthetic P8 B ->201; save sourceA/sourceB. GET village collection and search pages to
   confirm their shared envelope.
2. Admin PUT /villages/{villageId}/sources/{sourceA} with `{"citationDetails":"Synthetic page 4"}`
   ->201, repeat ->200; GET links ->array. This is village-level provenance only.
3. Contributor GET /source-references?q=Synthetic ->minimal page; full /sources/{sourceA}
   remains403. POST population B (the village population base path) with this valid
   JSON, substituting sourceA for12, and save claimA/version0:

   ```json
   {"sourceId":12,"populationValue":100,"referenceYear":2000,"comparisonContext":"Resident persons; synthetic boundary A","citationDetails":"Synthetic table 1","notes":"Private synthetic methodology"}
   ```

   Create same-source year2001/value110 (claimLater) and different-source sourceB,
   year2000/value105/same context (claimB). Both ->201. Repeating claimA identity409.
4. Anonymous GET B ->empty; pending detail/conflicts404. Contributor sees own pending
   DTOs/version; another contributor cannot edit them. Contributor review403 with valid
   CSRF. For admin self-review, use a separate admin-created synthetic year1999 claim;
   its review by the same admin403, not a bypass.
5. Separate verifier POST claimA/review and claimB/review with
   `{"expectedVersion":0,"decision":"APPROVE","reason":"Checked synthetic citation"}`
   ->200/version1. Reject claimLater with
   `{"expectedVersion":0,"decision":"REJECT","reason":"Synthetic methodology mismatch"}`
   ->200. Blank reason400. Public B?year=2000 now shows both approved alternatives,
   no private notes/reviewer fields; claimA/conflicts wraps claimB under alternatives.
6. Demonstrate stale edits on a new pending year2002 record. PUT its detail with
   `{"expectedVersion":0,"claim":{"sourceId":12,"populationValue":111,"referenceYear":2002,"comparisonContext":"Resident persons; synthetic boundary A","citationDetails":"Synthetic table 2"}}`
   (substitute sourceA) ->200/version1; repeat version0 ->409. Use latest private version
   for further writes. Approved detail PUT even at latest version409.
7. Contributor POST claimA/corrections with
   `{"expectedVersion":1,"populationValue":101,"citationDetails":"Synthetic erratum"}`
   ->201/new pending successor/version0; original stays APPROVED100. Reviewer approves
   successor with expectedVersion0; public history retains both approved revisions
   with lineage, without automatically selecting a canonical value.
8. Admin GET /audit-logs?entityType=POPULATION_RECORD&entityId={claimA} and successor
   target ->trusted actor/time/CREATE/APPROVE/CORRECT evidence. C/V audit reads403.
   Admin source/village DELETE with population dependencies409. Unlink association204;
   population still prevents source/village deletion. Logout each actor with current CSRF.

There is **no population DELETE endpoint**, including for demonstration records.
Reviewed evidence cannot be removed through a nonexistent cleanup API. Do not delete
rows directly, delete volumes or weaken FK constraints for cleanup. Retain synthetic
evidence or use an explicitly disposable test environment from the outset. Phase 8
does not execute this checklist or insert its fixtures into development.

## G. Requirements coverage and remaining decisions

Status applies to each requirement's full baseline scope, not a project completion
percentage. `Implemented` means the stated local capability is evidenced; `partial`
means meaningful clauses remain; `deferred` means no business implementation found;
`unverified` means available evidence cannot establish compliance.

| Requirement | Capability and evidence | Status | Limitation / remaining evidence |
| --- | --- | --- | --- |
| FR-01 | Village identity/affiliation/name-origin CRUD and search: VillageController/Service, VillageManagementTest, [village guide](villages.md) | Partial | Alternative names schema exists but no management API; q searches primary names, not a complete name-history feature |
| FR-02 | Coordinates/location/elevation/area fields validated in VillageRequest, VillageManagementTest | Partial | Neighbors schema has no API; external geography/provider workflow absent |
| FR-03 | Dated source-backed claims/history, validation, separate years: PopulationService, PopulationWorkflowTest, [population guide](population.md) | Implemented | Current provisional historical policy excludes projections; explicit context is human-supplied, no automatic equivalence/canonical value |
| FR-04 | history_entries/heritage_items exist in V1 and conceptual ERD | Deferred | No history/heritage business controllers/services/review/provenance workflow |
| FR-05 | economic_activities/facilities schema exists in V1 | Deferred | No agriculture/economy/facility business API; schema alone is not functionality |
| FR-06 | [architecture](architecture.md) and planned external-provider ADR describe intent | Deferred | No provider/client, resilience/cache policy or failure tests found |
| FR-07 | Source/village links, claim source/review/conflicts, persisted roles, audit: SourceProvenanceAuditTest, PopulationWorkflowTest, AuthenticationFlowTest | Partial | Other content provenance/review missing; permissions provisional; user-role administration (UC-11) absent; no canonical conflict resolution |
| API-01 | Versioned DTOs, validation/ProblemDetail, controlled queries, [guides](population.md), ApiExceptionHandlerTest and workflow tests | Partial | Relevant existing endpoints documented; remaining modules absent; no checked-in runnable Apidog collection or implemented OpenAPI/Swagger UI found |
| DATA-01 | JPA/PostgreSQL, V1–V3 constraints/indices, transactional services, [database](database.md)/population ERDs, PopulationMigrationTest | Partial | Migrations/test fixtures use raw SQL, but no selected application native-query example or measured query-optimization evidence; broader ERD remains a conceptual draft |
| NFR-01 | Modular service ports, [ADRs](adr), thin controllers, service integration/security tests | Implemented | Current modules evidenced; boundaries for future modules and final team approval remain open |
| NFR-02 | BCrypt/session/CSRF, env secrets, configured cookies, denied routes, safe errors/audits, Docker setup, authentication/provisioning tests | Partial | No immediate revocation, rate limiter, request-correlation/tracing strategy or complete environment-specific logging/operations evidence; CORS/deployment topology awaits team decision |
| NFR-03 | Unit/MVC/persisted-role/PostgreSQL/rollback/concurrency/migration tests and disposable fixture strategy | Partial | Covers implemented scope, not external failure handling or missing modules; test count is not proof of all requirements |
| NFR-04 | Load-testing intent documented in architecture/requirements | Deferred | No k6 scenarios/results, p95/throughput analysis or measured before/after optimization found |
| Process/documentation | README, setup, API guides, five historical ADRs; current branch inspected | Partial | Team contribution traceability/PR review history not audited here; broader performance/provider/deployment evidence incomplete |
| Original instructor specification | Only repository-organized assignment baseline available | Unverified | Original rubric unavailable; cannot assert full course compliance or final acceptance |

**Provisional policies requiring confirmation:** administrator-only village writes,
source/full provenance metadata and audit access; C/A submission/own-pending edits;
V/A review of others without self-review; approved-only public claims; minimal source
selection visibility; future-year rejection; exact comparison-context identity;
correction/revision display and retention; legacy attribution/adoption process. These
are implemented decisions in ADR-004/005 and current guides, not finalized instructor
rules. This handoff changes none of them and does not reassign teammate responsibilities.

**Deferred features:** unrelated content APIs, alternative-name/neighbor management,
external integration, role/user administration, registration/reset, canonical conflict
resolution, withdrawal/deletion/adoption workflows, broader audit retention/tamper
evidence and immediate session revocation. Frontend, deployment/CI and performance
implementation are outside this phase; NFR-04 remains project work, not optional proof.

**Team integration decisions:** confirm the provisional permissions/workflow; decide
frontend origin/cookies/CORS/HEAD/OPTIONS and lossless numeric handling; agree API-doc
delivery/approval; select provider/resilience and performance evidence; agree retention,
legacy adoption, any future canonical resolution and ownership of future work through
the team's existing process. No new permission, schema or endpoint is introduced here.

## H. Review findings and verification record

Static review covered README, requirements/use cases, architecture/database, all feature
guides, ADRs001–005, current controllers/security, DTOs/services, V1–V3 and test isolation.
No applicable AGENTS.md was found in this repository or its checked parent chain.
The architecture draft's undecided framework/auth wording was stale; current-document
clarification now separates selected technology and implemented contracts from future
plans. README links here and no longer suggests deleting persistent volumes as routine
cleanup. Accurate historical ADRs and dated test records are preserved.

No concrete workflow defect requiring a business-code fix was identified. No new
regression test was warranted; the existing suite already exercises the material
cross-module boundaries. Big-integer client handling, CORS/origins, unresolved policy
and missing features above need team decisions rather than silent contract changes.

### Executed today

Java21 was selected using the existing local JDK. These exact PowerShell commands
ran from the repository root (logs are ignored under target/):

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21'
$env:QARYATI_PROVISION_ENABLED = 'false'
.\mvnw.cmd -o test *> target/phase8-verification.log
# Initial attempt: Docker was stopped; disposable DB initialization failed.
docker desktop start
docker info --format '{{.ServerVersion}}'
.\mvnw.cmd -o test *> target/phase8-suite.log
git diff --check
```

The initial attempt did not establish a passing full suite: Docker initialization
failed. Starting Docker Desktop resolved the environmental blocker; docker info
confirmed the engine available. The rerun completed **232 tests, zero failures,
zero errors, zero skips — BUILD SUCCESS**, in 2m55s. No source/test change was needed.
Offline mode (-o) used already-cached Maven artifacts; on a fresh installation use
`.\mvnw.cmd test` with dependency access instead. Java21 and Docker are still required.

Existing automated coverage executed by that suite includes:

| Boundary | Existing test evidence |
| --- | --- |
| Real DAO login, cookies/session/CSRF, safe profile, persisted roles, provisioning | [AuthenticationFlowTest](../src/test/java/com/qaryati/user/AuthenticationFlowTest.java), [ProvisioningRunnerTest](../src/test/java/com/qaryati/user/ProvisioningRunnerTest.java) |
| Route/method authorization and safe validation/error handling | [MethodAuthorizationTest](../src/test/java/com/qaryati/config/MethodAuthorizationTest.java), [ApiExceptionHandlerTest](../src/test/java/com/qaryati/config/ApiExceptionHandlerTest.java), persisted-role workflow tests |
| Village search/CRUD/FKs and source/link/audit integration | [VillageManagementTest](../src/test/java/com/qaryati/village/VillageManagementTest.java), [SourceProvenanceAuditTest](../src/test/java/com/qaryati/source/SourceProvenanceAuditTest.java), constraint-classification tests |
| Population ownership/visibility/review/corrections, versions, duplicate/edit/review races, lineage, dates and rollback | [PopulationWorkflowTest](../src/test/java/com/qaryati/population/PopulationWorkflowTest.java), [PopulationConstraintTest](../src/test/java/com/qaryati/population/PopulationConstraintTest.java) |
| Real V1/V2/V3 initialization and legacy V2-to-V3 preservation | [PostgresTestConfiguration](../src/test/java/com/qaryati/PostgresTestConfiguration.java), [PopulationMigrationTest](../src/test/java/com/qaryati/population/PopulationMigrationTest.java), service-connected workflow containers |
| Atomic audit flush/commit failure and explicit rollback; no-op and retained history | SourceProvenanceAuditTest and PopulationWorkflowTest |

Persistence verification used PostgreSQL17 Testcontainers/@ServiceConnection, not
development credentials. No test/Flyway/security disabling or development fixtures
were used. Synthetic audit rejection triggers belong only to disposable DBs.

README/docs local relative file links were checked programmatically for existing
targets, and the final diff passed whitespace review and a changed-file check for
accidental secrets/unrelated changes. The changed files are exactly README.md,
docs/architecture.md and this docs/team-handoff.md. No actual credentials, generated
files, business code, tests, migrations, dependencies or runtime settings were added
or changed. Historical ADRs/requirements/use cases were preserved. Branch stays Raya.

### Not executed / limits of this evidence

The manual checklist, browser/Apidog requests, Compose app build/startup/log checks,
account provisioning, development migration application, real 30-minute idle timeout
and real browser CORS behavior were **not executed**. Setup addresses/settings were
verified from Compose/application/security code, not by deploying/rebuilding the app.
No development DB rows/accounts/roles were read or modified for these checks, and
its current Flyway version was not inspected; teammates must not infer it from tests.
No commit, push, PR, merge, branch switch or deployment was performed. There is no
remaining test blocker after Docker became available. Missing project features and
team decisions in section G remain open, regardless of this passing integration run.

Suggested commit message: `docs: add verified Qaryati team integration handoff`.
