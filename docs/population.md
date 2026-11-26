# Phase 7 population records and review

Implemented 2026-10-21 on Raya. The original instructor specification is unavailable,
so full compliance cannot be verified. This implementation follows requirements.md
FR-03/07, API-01, DATA-01, NFR-01/02/03; use-cases.md UC-05/06/10; database.md 3.6/7;
ADR-002/003/004, and the explicit Phase 7 instruction. Exact workflow, visibility,
future-year and comparability decisions below are **provisional implementation policy**,
not invented instructor requirements. [ADR-005](adr/ADR-005-population-review-and-competing-evidence.md)
explains alternatives and trade-offs. No existing population API or team implementation
was present locally to reuse; Phase 6 source/audit/security services are reused.

## HTTP contract

Let B = `/api/v1/villages/{villageId}/population-records`.

| Method/path | Success | Contract |
| --- | --- | --- |
| GET B | 200 page | Visible history; year/source/status filters |
| GET B/{recordId} | 200 DTO | Nested village must own record; hidden/missing -> 404 |
| POST B | 201 + Location | New PENDING initial claim |
| PUT B/{recordId} | 200 | Own PENDING claim, full replacement, expectedVersion required |
| POST B/{recordId}/review | 200 | Other user's pending claim, expectedVersion and decision |
| POST B/{recordId}/corrections | 201 + Location | Own reviewed claim, expectedVersion, next pending revision |
| GET B/{recordId}/conflicts | 200 envelope | Visible alternative sources with potentially disagreeing comparable counts |
| GET /api/v1/source-references | 200 page | Minimal citation selection, authenticated C/V/A only |

There is no population delete, withdrawal, canonical selection or resolution route.
Unmatched methods remain denied. CSRF precedes route authorization: missing CSRF
can yield 403 even for anonymous writes; with valid CSRF protected anonymous writes
return 401. Role/ownership/self-review denials return 403. Validation -> 400;
missing source/village/nested record or hidden record -> 404; known duplicate,
stale version, invalid transition or no-change correction -> 409. Unrelated DB
failures remain 500. All use the existing safe ProblemDetail contract.

Create example (substitute existing sourceId):

```json
{
  "sourceId": 12,
  "populationValue": 1250,
  "referenceYear": 2000,
  "referenceDate": null,
  "comparisonContext": "Usual resident persons; documented village boundary A",
  "citationDetails": "Report table 3, page 9",
  "notes": "Private methodology notes for review"
}
```

Required: positive existing sourceId, nonnegative signed BIGINT populationValue,
nonblank comparisonContext, and referenceYear or referenceDate. Year uses signed
INTEGER storage (no invented historical lower bound); date-only derives year;
when both appear they must agree with V1's PostgreSQL EXTRACT(YEAR) constraint.
ISO dates use proleptic numbering; for BCE dates, the stored referenceYear uses
PostgreSQL's historical negative numbering (ISO 0000 date -> year -1 / 1 BC;
ISO -0001 -> year -2). Year-only input preserves the full signed INTEGER domain,
including zero, without inventing a lower bound. Dates must fit PostgreSQL
(minimum proleptic year -4712) and must not be future;
years cannot exceed the current UTC year. Future projections are deliberately
unsupported pending a projection policy. Zero and Long.MAX_VALUE counts are valid;
overflow/negative values are 400. Context is stripped and at most 256 characters
(new VARCHAR(256) schema limit, keeping the unique identity index bounded). Context
must explicitly identify the measure and geographic boundary. It is case-sensitive;
different context text does not prove semantic difference or equivalence.
Existing TEXT notes/citation have no invented length ceiling. Public citations and
context should contain publication-safe business information; notes are private.

Clients cannot set villageId, submitter, state, reviewer, review time, version,
revision, supersedesId or audit fields in create. Unknown JSON fields are rejected.
Submitter/reviewer/timestamps derive from trusted persisted session identity/server.
A village-source link is neither required nor sufficient evidence: every population
claim explicitly references its own source. Source URLs are never fetched.

PUT example:

```json
{
  "expectedVersion": 0,
  "claim": {
    "sourceId": 12,
    "populationValue": 1251,
    "referenceYear": 2000,
    "comparisonContext": "Usual resident persons; documented village boundary A",
    "citationDetails": "Report table 3, page 10",
    "notes": "Private corrected methodology"
  }
}
```

All claim fields are replaced; omitted optional date/citation/notes are cleared.
An unchanged pending PUT leaves version, timestamp and event count unchanged.
A notes-only change increments version and audits changedFields=notes while omitting
the raw private note. Meaningful changes return a new version. Read the private
DTO's version before each write; stale versions return 409 even for no-op requests.
Version is not a client-assigned stored field. A row lock protects checks and flush;
@Version and DB uniqueness add safeguards. Edit/review races and competing decisions
cannot both apply at the same expected version. Role snapshots refresh at login,
as before; this phase adds no session/identity rewrite.

Review examples:

```json
{"expectedVersion":1,"decision":"APPROVE","reason":"Checked cited table"}
```

```json
{"expectedVersion":1,"decision":"REJECT","reason":"Cited table uses households rather than persons"}
```

Decision is APPROVE or REJECT. Rejection requires a stripped nonblank reason;
approval reason is optional. Review metadata/reasons remain private. Repeated or
contradictory decisions on reviewed data are 409, not another event.

Correction example, targeting a reviewed record's **current** version:

```json
{"expectedVersion":2,"populationValue":1252,"citationDetails":"Erratum page 2","notes":"Private correction explanation"}
```

The new revision has its own id/version=0/PENDING status, same observation/source/
context, supersedesId pointing at the reviewed original, and a fresh review requirement.
It does not change the original or its version/status/value. Only one successor
may be created per reviewed record, enforced by a DB unique constraint. Correct
the latest reviewed successor again for further changes, including after rejection.
A correction must change count, citation or notes. A pending correction can change
those fields but cannot change its source/year/date/context identity. A different
source/observation is a new initial claim. Public history retains all APPROVED
revisions, with approved-parent links; no revision is silently promoted as canonical.
An approved correction to a rejected original has public supersedesId=null to avoid
exposing a hidden predecessor. Private readers retain full lineage.

## Governorate population summary (native SQL)

GET `/api/v1/population-summaries/governorates` is public and returns one row per
governorate: `villageCount`, `villagesWithApprovedPopulation`,
`villagesWithCompetingClaims`, `latestPopulationLow`, `latestPopulationHigh`,
`earliestReferenceYear` and `latestReferenceYear`.

Only workflow-managed `APPROVED` claims count, and an approved claim that has an
approved correction successor is replaced by that successor. Pending, rejected and
legacy evidence is excluded. For each village the latest approved reference year is
used. Consistent with ADR-005, competing approved claims for that year are **not**
resolved into a winner: the low total sums each village's smallest claim and the high
total its largest, and `villagesWithCompetingClaims` counts villages where they differ.
Villages without a governorate are not included. The aggregate is the native query
`PopulationRepository.summarizeByGovernorate` (CTE, `RANK()` window, `FILTER`).

## Permissions, state and visibility

| Operation | Anonymous / roleless | CONTRIBUTOR | VERIFIER | ADMINISTRATOR |
| --- | --- | --- | --- | --- |
| Population reads | APPROVED managed only | Approved plus own claims | All claims including legacy | All claims including legacy |
| Create | Denied | Allowed | Denied unless also C/A | Allowed |
| Edit | Denied | Own PENDING only | Denied unless also C/A owner | Own PENDING only |
| Review | Denied | Denied unless also V/A | Other user's PENDING | Other user's PENDING |
| Correction | Denied | Own reviewed only | Denied unless also C/A owner | Own reviewed only |
| Source selection | Denied | Minimal lookup | Minimal lookup | Minimal lookup |
| Full source CRUD/audit reads | Existing policy | Denied | Denied | Existing administrator policy |

Multiple roles combine grants but never bypass ownership or self-review rules.
No special ADMINISTRATOR edit-any or self-approval exemption exists. Suitable
Spring service proxy guards complement HTTP rules and ownership/state checks.

| From | Action/actor | Result |
| --- | --- | --- |
| No claim | Create by C/A | PENDING, server submitter, revision 0 |
| Own PENDING | Meaningful PUT by C/A with current version | PENDING, version increments |
| PENDING | APPROVE by different V/A with current version | APPROVED, server reviewer/time |
| PENDING | REJECT by different V/A with reason/current version | REJECTED, server reviewer/time |
| Own APPROVED/REJECTED | Correction by C/A, no successor, current version | Original retained; new PENDING successor |
| Reviewed | PUT/review again | 409 |
| LEGACY_UNREVIEWED | Review/edit in this workflow | 409 or ownership denial; future attribution process required |

Anonymous/public DTO example after approval:

```json
{
  "id": 31,
  "villageId": 5,
  "populationValue": 1251,
  "referenceYear": 2000,
  "referenceDate": null,
  "comparisonContext": "Usual resident persons; documented village boundary A",
  "citationDetails": "Report table 3, page 10",
  "source": {"id":12,"title":"Synthetic report A","sourceType":"report","publicationDate":null},
  "status":"APPROVED",
  "revision":0,
  "supersedesId":null
}
```

Private DTOs additionally expose version, createdBy/createdAt/updatedAt, notes,
reviewedBy/reviewedAt/decisionReason and workflowManaged to the owner or reviewers.
Other contributors see public DTOs for others' approved evidence, not private notes.
Public DTOs contain no actor/review notes, versions or audit objects. Hidden detail
and conflict anchors return 404. List counts/filtering/pagination and alternative
claims all apply visibility in SQL before pagination. Asking status=PENDING or
REJECTED never bypasses visibility, including authenticated roleless readers.

The minimal source-reference selection publishes only id/title/type/publicationDate
to C/V/A. Approved claim DTOs intentionally publish that same limited reference to
readers; URL, source-wide citation/author and other metadata remain restricted. This
is the narrowly scoped dependency for source selection, not a source CRUD grant.
Metadata titles can change through existing audited admin source updates; the claim
stores a source reference, not an immutable copy of an external document.

## Search, duplicate identity and potential conflicts

Population search and conflicts support `year`, `sourceId`, `status`, `page=0`,
`size=20` (1..100), `sort=referenceYear` (id/referenceYear/populationValue/createdAt),
`direction=asc` (asc/desc). Non-id sorting adds ascending id as a stable tie-breaker.
Offset must fit signed INTEGER. Results have content/page/size/totalElements/
totalPages/first/last/sort/direction. No existing array contract was changed.

GET /source-references uses q (literal title substring, not author), optional sourceType,
page/size, sorts id/title/publicationDate, direction; same SourceSearch defaults id/asc,
size20/max100 and safe literal wildcard escaping. Only the four minimal fields appear.

- Duplicate initial claim: same village + effective year + exact date (or annual
  precision) + source + stripped case-sensitive context. Different count is still a
  duplicate for that identity. DB index includes revision and NULLS NOT DISTINCT.
- Competing evidence: different sources may coexist. Potential disagreement requires
  same village/year, same exact date or both annual precision, exactly matching
  submitted context, and different population counts.
- Different years, dates, boundaries/measures/contexts are separate observations.
  Matching natural-language context remains a human assertion. Different wording can
  under-detect disagreement; no automatic geographic/methodology equivalence is claimed.
- Equal counts are corroboration, not disagreements. Same-source revisions are linked
  corrections, not competing-source conflict alternatives.
- No averaging, largest/newest winner, canonical selection or conflict resolution is
  implemented. Multiple approved source-backed values are all returned.

Conflict response:

```json
{
  "anchorId":31,
  "assessment":"POTENTIAL_DISAGREEMENT",
  "comparisonBasis":"Same village, year, exact date or annual precision, and submitted comparison context; different sources and counts. Context requires human verification.",
  "alternatives":{"content":[],"page":0,"size":20,"totalElements":0,"totalPages":0,"first":true,"last":true,"sort":"referenceYear","direction":"asc"}
}
```

The alternatives page contains visible record DTOs with counts and source references;
an empty page means no matching **visible candidates**, not proof of historical truth.
Anonymous alternatives are approved only, even when hidden competing claims exist.

## Persistence, migration and auditing

V3__population_review.sql is the next forward migration after V2. V1/V2 are unchanged.
It adds comparison_context VARCHAR(256), citation_details TEXT, reviewed_by/time/
reason, version, revision, supersedes_id, workflow_managed and legacy status snapshot.
New non-cascading reviewer/self FKs, unique successor, managed-claim NULLS NOT DISTINCT
partial unique index, workflow integrity check and source FK index preserve evidence.
The original FK checks/nonnegative/year-date consistency constraints remain active.

Existing rows keep IDs/counts/source/year/date/notes/submitter/timestamps. Original
verification_status is copied to legacy_verification_status; every existing row becomes
LEGACY_UNREVIEWED/workflow_managed=false. No old approval text is trusted, actors or
sources invented, duplicate rows deleted or dates fabricated. Legacy rows do not
participate in new duplicate uniqueness, are not public, and are inspectable by V/A
and an original contributor when the existing persisted created_by identifies them.
They cannot be approved through this workflow; adoption needs a future attribution
policy. New imports must likewise explicitly go through a future trusted process.

```mermaid
erDiagram
    VILLAGES ||--o{ POPULATION_RECORDS : observations
    SOURCES ||--o{ POPULATION_RECORDS : primary_evidence
    USERS o|--o{ POPULATION_RECORDS : submits
    USERS o|--o{ POPULATION_RECORDS : reviews
    POPULATION_RECORDS o|--o| POPULATION_RECORDS : next_revision
    USERS o|--o{ AUDIT_LOGS : acts
```

Population -> village existence/source-reference/user identity/audit services;
no cross-module repository writes or reverse dependency. No new runtime dependency,
secret or config variable is introduced. Source/village deletion still returns 409
for population FK dependencies (including rejected/legacy records); no evidence or
audit history is cascade-deleted and no population DELETE exists.

Audit target POPULATION_RECORD; actions CREATE, UPDATE, APPROVE, REJECT, CORRECT.
CORRECT targets the successor and includes supersedesId/revision. Selected maps contain
observation/source/count/context/citation/state/submitter/reviewer/time/reason/lineage.
Free-form methodology notes are omitted; notes-only edits identify the changed field.
No request/session/password/token object is serialized. CurrentActor uses stable
persisted account ID. Business mutation and audit persist in one transaction; required
audit failure at flush or deferred commit rolls everything back. No-op PUT, validation,
permission denial, stale version, duplicate and invalid transition leave no successful
event. Rejected review is a successful REJECT decision event, not a failed request.
UTC offsets identify timestamp semantics; audit history is not cryptographically
tamper-proof, and privileged DB writes can bypass application auditing.

Tests run V1..V3 only in disposable PostgreSQL. Development was read-only inspected at
V2; this task does not apply V3 or insert demonstration data there. To use Phase 7
manually, supply existing runtime credentials and start the updated app, allowing
Flyway to apply V3 normally. Never reset DB/volumes or bypass FKs for cleanup.

## Manual Apidog walkthrough (documented, not executed)

1. Use Java 21/Docker and existing runtime DB credentials from the environment. Host
   DB URL is jdbc:postgresql://localhost:5433/qaryati; Docker uses postgres:5432.
   Start updated app manually; for Compose `docker compose up -d --build app`.
   This normal startup applies V3. Do not run a volume/database reset.
2. Provision **separate new unused** local contributor and verifier usernames, plus
   an administrator if needed, using the [safe provisioning flow](authentication.md).
   For each one-time startup set QARYATI_PROVISION_ENABLED=true, username, the desired
   QARYATI_PROVISION_ROLE (CONTRIBUTOR/VERIFIER/ADMINISTRATOR), and password via private
   environment/credential prompt. Existing accounts are never promoted/reset. Afterwards
   remove QARYATI_PROVISION_PASSWORD and set ENABLED=false, recreating/restarting the
   app without provisioning. Never store secrets in this guide/exported Apidog files.
3. Set baseUrl=http://localhost:8080. For **each actor use a separate cookie jar**.
   GET /api/v1/auth/csrf; retain JSESSIONID/token/headerName. POST /api/v1/auth/login
   as x-www-form-urlencoded username/password with X-CSRF-TOKEN. Expect200; GET
   /api/v1/auth/me confirms roles. Refresh GET csrf after login. Use that actor's
   session cookie and fresh CSRF header on every write. No Basic/Bearer configuration.
4. As administrator POST /api/v1/villages with
   `{"nameAr":"قرية اختبار اصطناعية P7","nameEn":"Synthetic P7 village"}` ->201,
   save villageId. POST /api/v1/sources twice with
   `{"title":"Synthetic P7 report A","sourceType":"report"}` and
   `{"title":"Synthetic P7 report B","sourceType":"report"}` ->201; save sourceA/B.
   These prerequisites are synthetic; no village-source link is needed for record evidence.
5. As contributor GET /api/v1/source-references?q=Synthetic&page=0&size=20. Verify only
   id/title/type/publicationDate; GET full /sources/{sourceA} still403. POST B with
   the create JSON above, substituting sourceA, year2000/value1250/context as given.
   Save recordA/version0. POST same source/context year2001/value1300 ->201, save
   recordLater. POST sourceB/year2000/value1260/same context ->201, save recordB.
   Repeating sourceA/year2000/context ->409 with no event. All new records PENDING.
6. In an anonymous jar GET B ->empty page; each pending detail/conflicts ->404.
   Contributor sees their own three records with versions; a different contributor
   cannot edit them (403 with valid CSRF). Anonymous status=PENDING stillempty.
   Contributor POST recordA/review with `{"expectedVersion":0,"decision":"APPROVE"}`
   ->403 even with valid CSRF. An admin cannot review a claim they created themselves;
   test with a separate synthetic year1999 claim made by that admin ->403.
7. As separate verifier GET B?status=PENDING ->reviewable page. POST recordA/review
   and recordB/review with `{"expectedVersion":0,"decision":"APPROVE","reason":"Checked cited report table"}`
   ->200, each version1. POST recordLater/review with
   `{"expectedVersion":0,"decision":"REJECT","reason":"Methodology does not match the cited table"}`
   ->200. Blank rejection reason ->400 and no mutation. Repeat review with latest
   version ->409 invalid transition; stale version0 ->409.
8. Anonymous GET B?year=2000 ->two APPROVED source-backed values1250/1260, no winner;
   GET recordA/conflicts ->POTENTIAL_DISAGREEMENT with recordB under alternatives.
   Rejected/pending details and their conflict anchors remain404; their internal notes
   never appear in public collections/details/alternatives. Public source omits URL.
9. Demonstrate stale versions on a **new pending year2002** claim: contributor POST B
   sourceA/year2002/value1350/same context ->201/version0. PUT its detail with the PUT
   envelope above adapted to year2002/value1351/expectedVersion0 ->200/version1.
   Repeat expectedVersion0 ->409. Reviewer using version0 ->409; GET fresh private
   detail/version1 before reviewing. Identical PUT at current version ->200 without
   version/audit bump. PUT approved recordA even at current version ->409.
10. As contributor POST recordA/corrections with
    `{"expectedVersion":1,"populationValue":1252,"citationDetails":"Synthetic erratum page 2","notes":"Private correction explanation"}`
    ->201/new id/version0/PENDING/revision1. Original stays APPROVED1250. Reviewer
    reviews the successor using expectedVersion0 ->APPROVED. Anonymous history now
    preserves both approved revisions with lineage; no automatic canonical replacement.
11. As admin GET /api/v1/audit-logs?entityType=POPULATION_RECORD&entityId={recordA}
    ->CREATE/APPROVE with trusted actor IDs/time and selected state/source values.
    Query successor ID for CORRECT/APPROVE; pending2002 ID for UPDATE. Use action,
    actorUserId, from/to and paging filters as needed. Confirm denied/stale/duplicate
    requests did not add successful events. Contributor/verifier audit GET ->403.
12. As admin DELETE sourceA or village while dependent claims exist ->409 without
    loss. Do **not** delete reviewed evidence, alter FKs, or reset volumes to clean up.
    Keep the named synthetic fixtures for evidence or run the scenario solely against
    a separate disposable test environment. Logout each jar using its current CSRF
    header; provisioning stays disabled. No demonstration data is inserted by this task.

## Tests and limits

Use Java 21, running Docker and the Maven Wrapper. No development DB credentials are
required for tests; every persistence test uses isolated PostgreSQL/Testcontainers.

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21' # adjust locally
$env:QARYATI_PROVISION_ENABLED = 'false'
.\mvnw.cmd '-Dtest=PopulationWorkflowTest,PopulationMigrationTest,PopulationConstraintTest' test
.\mvnw.cmd test
```

Tests cover real persisted-role sessions/CSRF, source-backed history/lookup, years/
date precision/context/values, public projection and filters, ownership/self-review,
rejection and corrections, expected versions, DB duplicates, concurrent create/edit/
review/correction, dependencies, no-ops, transactional audit flush/commit failure and
outer rollback. Migration tests start at V2 with duplicate legacy evidence including
old APPROVED text and missing actors, then migrate to V3. Constraint unit tests require
known key plus matching SQLSTATE. Existing authentication/source/village/audit/error
regressions remain enabled; security and Flyway are not disabled.

Deferred: legacy attribution/adoption, canonical resolution, withdrawals/deletion,
projections, multiple sources per claim, automatic geographic/measure equivalence,
public source CRUD, audit tamper evidence, external integrations/frontend and unrelated
content modules. Manual synthetic evidence cannot be deleted through this phase's API.

## Requirement mapping

| Baseline source | Phase 7 evidence |
| --- | --- |
| requirements.md FR-03; UC-05/06 | Dated history, count/year/date validation, per-record source, separate years and paginated village history |
| requirements.md FR-07; UC-10 | Provisional permissions/ownership, explicit review, retained competing evidence and audited state changes |
| requirements.md API-01 | Versioned nested DTO APIs, controlled filtering/sorting/paging, ProblemDetail and exact Apidog scenario |
| requirements.md DATA-01; database.md 3.6/7 | ORM, V3 forward migration, DB duplicate/FK/revision integrity, same-transaction audit and implemented ERD |
| requirements.md NFR-01; ADR-002 | Population owns workflow; village/source/user/audit service ports; no module cycles or generic workflow framework |
| requirements.md NFR-02/03; ADR-003/004 | Stable persisted actor/session/CSRF, private DTOs, real-role PostgreSQL concurrency/migration/audit rollback tests |
| Phase 7 explicit fallback instruction; ADR-005 | Pending review, another reviewer, immutable evidence/corrections, restricted source lookup and approved-only public history |

The original specification is unavailable, and the baseline leaves review details
open. Requirements/use cases were not edited to present these decisions as approved
instructor rules. External integration/performance work is not claimed complete.


## Changed-file manifest

Added:
- `docs/adr/ADR-005-population-review-and-competing-evidence.md`
- `docs/population.md`
- `src/main/java/com/qaryati/population/CorrectionRequest.java`
- `src/main/java/com/qaryati/population/PopulationConflicts.java`
- `src/main/java/com/qaryati/population/PopulationController.java`
- `src/main/java/com/qaryati/population/PopulationEdit.java`
- `src/main/java/com/qaryati/population/PopulationPage.java`
- `src/main/java/com/qaryati/population/PopulationRecord.java`
- `src/main/java/com/qaryati/population/PopulationRepository.java`
- `src/main/java/com/qaryati/population/PopulationRequest.java`
- `src/main/java/com/qaryati/population/PopulationSearch.java`
- `src/main/java/com/qaryati/population/PopulationService.java`
- `src/main/java/com/qaryati/population/PopulationView.java`
- `src/main/java/com/qaryati/population/ReviewRequest.java`
- `src/main/java/com/qaryati/source/SourceReference.java`
- `src/main/java/com/qaryati/source/SourceReferenceController.java`
- `src/main/java/com/qaryati/source/SourceReferenceService.java`
- `src/main/resources/db/migration/V3__population_review.sql`
- `src/test/java/com/qaryati/population/PopulationConstraintTest.java`
- `src/test/java/com/qaryati/population/PopulationMigrationTest.java`
- `src/test/java/com/qaryati/population/PopulationWorkflowTest.java`

Modified:
- `README.md`
- `docs/api-errors.md`
- `docs/architecture.md`
- `docs/authentication.md`
- `docs/authorization.md`
- `docs/database.md`
- `docs/sources-provenance-audit.md`
- `docs/villages.md`
- `src/main/java/com/qaryati/audit/AuditLog.java`
- `src/main/java/com/qaryati/audit/AuditSearch.java`
- `src/main/java/com/qaryati/config/SecurityConfig.java`
- `src/main/java/com/qaryati/village/VillageService.java`
- `src/test/java/com/qaryati/source/SourceProvenanceAuditTest.java`


## Executed verification — 2026-10-21

All commands used Java 21/Maven Wrapper. Docker Desktop was stopped initially;
that first baseline attempt could not initialize isolated databases. Starting Docker
Desktop resolved this environment blocker without rebuilding/deploying the app.

| Command/check | Actual result |
| --- | --- |
| `.\mvnw.cmd -o test` unchanged baseline (Docker available) | 179 executed: 178 passed, 1 audit-test false positive, zero errors/skips |
| `.\mvnw.cmd -o '-Dtest=PopulationWorkflowTest' test` initial checkpoint | 41 passed, zero failures/errors/skips |
| `.\mvnw.cmd -o test` first expanded suite | 229 passed, zero failures/errors/skips |
| `.\mvnw.cmd -o test` after correction-lineage privacy/opaque-session fixture | 229 passed, zero failures/errors/skips |
| `.\mvnw.cmd -o '-Dtest=PopulationWorkflowTest#bceDatesRespectTheExistingPostgresYearConsistencyConstraint' test` | 3 passed, including earliest supported date |
| `.\mvnw.cmd -o test` final complete suite | **232 passed, zero failures/errors/skips** |
| `git diff --check` | Passed |
| Read-only development Flyway version query | V2 before and after; V3 not applied to development |

Final count: 179 existing tests plus 53 new (45 population integration cases,
7 constraint classification cases, 1 real forward-migration case). The baseline
failure searched all JSON for a short numeric MockHttpSession ID, colliding with
legitimate IDs/timestamps. The fixture now copies the actual persisted login's
session attributes into an opaque test session; the original exact session-ID,
CSRF/token, signed-URL and credential leakage assertions remain, plus explicit
session-field checks. No production authentication behavior was weakened.

Final full-run log: ignored target/phase7-complete.log. Earlier checkpoints are in
ignored target/phase7-*.log. Required audit-failure tests intentionally log synthetic
flush/commit errors while asserting safe 500 responses and complete rollback. No
remaining test/environment blocker exists. No database credentials are needed for
tests, security/Flyway were not disabled, and no tests were skipped.

Final review found only the intended source/test/docs/V3 files; no generated files
or actual credentials were added. Requirements/use cases, V1/V2, dependencies and
runtime configuration remain unchanged. Branch stays Raya. No demonstration rows,
account provisioning or rejection triggers were installed in development. No branch
switch, commit, merge, push, PR or deployment was performed. The manual Apidog
walkthrough is documented only; it has not been executed against development.

Suggested commit message: `feat: add population claims, review and competing evidence`
