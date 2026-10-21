# Phase 4: authorization for the current application

Phase 4 established an explicit HTTP allowlist, deny-by-default routing and
Spring method-security infrastructure. Phase 5 now also implements public village
details/search and protected village creation, replacement and deletion. Phase 6
adds restricted source/provenance operations and audit reads; see
[Sources, provenance and auditing](sources-provenance-audit.md). Phase 7 adds
[population review and approved-only public history](population.md), with the
explicit provisional permissions below. See also [Village API](villages.md).

The working tree was clean on branch Raya at inspection. No schema or account
data changes were required for Phase 4. Phase 6 adds only the V2 association schema,
not account changes. The original instructor specification/rubric is not
available; full compliance cannot be verified against that original source.

## Sources and policy status

- `requirements.md` FR-07 requires permissions for protected operations; API-01
  requires appropriate statuses and structured errors; NFR-01/02/03 cover module
  boundaries, security and tests. It does not assign every role to every action.
- `use-cases.md` actors, UC-01/02/06 and cross-cutting rules describe public
  reading; UC-03 through UC-11 describe proposed actors for future operations.
  That document explicitly leaves final roles, ownership and transitions open.
- `database.md` sections 4.1–4.3, the V1 migration, AccountProvisioner and
  DatabaseUserDetailsService define the existing identity/role implementation.
- `authentication.md` and ADR-003 document the existing session flow, profile,
  CSRF, provisioning and role snapshots. Application configuration exposes only
  Actuator health and info; Phase 3 required authentication for both.
- Phase 5's ADMINISTRATOR-only village write fallback follows the explicit phase
  instruction for unspecified permissions. Draft UC-03/04 actors are not approved
  operation grants; contributor/verifier writes still require policy confirmation.
- Phase 6 uses the requested ADMINISTRATOR fallback for source/provenance mutations
  and audit reads. No prior public source-read contract existed; metadata and
  provenance reads also remain ADMINISTRATOR-only pending visibility confirmation.
- The restrictive HTTP fallback below is an implementation safety decision
  requested for Phase 4, not an invented instructor rule. Requirements and use
  cases are not edited to imply that these decisions were already approved.

Supported role names are **CONTRIBUTOR**, **VERIFIER**, **ADMINISTRATOR**. A
read-only check of the local database on 2026-10-19 found only CONTRIBUTOR populated;
the other supported roles are exercised in isolated fixtures, not seeded into
development data. Anonymous visitors are not a persisted VISITOR role.

## Implemented production matrix

“Allowed” means authorization permits the operation; validation, credentials,
database availability and CSRF can still determine its response. C/V/A are the
three supported roles above. A roleless authenticated account retains access to
its own profile and the previously authenticated infrastructure reads.

| Operation | Anonymous | C | V | A | Authenticated, no roles | Conditions/source |
| --- | --- | --- | --- | --- | --- | --- |
| GET `/api/v1/governorates` | Allowed, 200 | Allowed | Allowed | Allowed | Allowed | Existing public contract; UC-01 / authentication.md |
| GET `/api/v1/villages` | Allowed, 200 | Allowed | Allowed | Allowed | Allowed | Existing public contract; UC-01; empty array remains successful |
| GET `/api/v1/villages/search` | Allowed, 200 | Allowed | Allowed | Allowed | Allowed | Implemented database search/filter/page/sort; UC-01 / API-01 |
| GET `/api/v1/villages/{id}` | Allowed | Allowed | Allowed | Allowed | Allowed | Implemented core details; 200 or 404; UC-02 / FR-01/02 |
| POST `/api/v1/villages` | 401* | 403* | 403* | Allowed, 201 | 403* | ADMINISTRATOR fallback requiring policy confirmation; Phase 5 instruction |
| PUT `/api/v1/villages/{id}` | 401* | 403* | 403* | Allowed, 200 | 403* | Same explicit fallback; full replacement, valid CSRF |
| DELETE `/api/v1/villages/{id}` | 401* | 403* | 403* | Allowed, 204 or dependency 409 | 403* | Same fallback; preserve dependents through actual FKs |
| GET `/api/v1/sources`, `/api/v1/sources/{id}` | 401 | 403 | 403 | Allowed, 200 | 403 | Source privacy fallback; no previous approved public visibility |
| POST/PUT/DELETE implemented source routes | 401* | 403* | 403* | Allowed, 201/200/204 | 403* | Phase 6 explicit restrictive write fallback; reference conflicts 409 |
| GET village-source associations | 401 | 403 | 403 | Allowed, 200 array | 403 | Avoid exposing private nested source metadata |
| PUT/DELETE village-source association | 401* | 403* | 403* | Allowed, 201/200/204 | 403* | Phase 6 fallback; only citation metadata, no actor/verification assignment |
| GET `/api/v1/audit-logs` | 401 | 403 | 403 | Allowed, 200 page | 403 | Phase 6 restricted audit-read fallback |
| GET population history/detail/conflicts | Approved only | Approved + own | All | All | Approved only | SQL visibility before pagination; hidden detail/anchor 404; private DTOs only owner/reviewers |
| POST village population collection | 401* | Allowed | 403* | Allowed | 403* | New PENDING claim, trusted actor; Phase 7 provisional policy |
| PUT population detail | 401* | Own PENDING | 403* | Own PENDING | 403* | Expected version; no edit-any admin bypass |
| POST population review | 401* | 403* | Other user's PENDING | Other user's PENDING | 403* | No self-review including admin; rejection reason and expected version |
| POST population corrections | 401* | Own reviewed | 403* | Own reviewed | 403* | New PENDING successor; original immutable; expected version |
| GET `/api/v1/source-references` | 401 | Minimal lookup | Minimal lookup | Minimal lookup | 403 | id/title/type/publicationDate only; source CRUD permissions unchanged |
| Population DELETE | 401* | 403* | 403* | 403* | 403* | No destructive API for evidence |
| Audit mutation routes | 401* | 403* | 403* | 403* | 403* | No public creation/edit/delete, including for administrators |
| GET `/api/v1/auth/csrf` | Allowed, 200 | Allowed | Allowed | Allowed | Allowed | Existing CSRF/session infrastructure; ADR-003 |
| POST `/api/v1/auth/login` | Allowed | Allowed | Allowed | Allowed | Allowed | Valid CSRF and form credentials; success 200, invalid credentials 401; ADR-003 |
| GET `/api/v1/auth/me` | 401 | Allowed, 200 | Allowed, 200 | Allowed, 200 | Allowed, 200 | Only the current security principal's profile; authentication.md |
| POST `/api/v1/auth/logout` | Allowed | Allowed | Allowed | Allowed | Allowed | Valid CSRF for caller's session; 204, including an anonymous session; ADR-003 |
| GET `/actuator/health`, `/actuator/info` | 401 | Allowed, 200 | Allowed, 200 | Allowed, 200 | Allowed, 200 | Preserve existing authenticated infrastructure policy; application.yaml / Phase 3 config |
| Any other direct route/method | 401* | 403* | 403* | 403* | 403* | Explicit deny fallback; Phase 4 restrictive-default decision |

*CSRF is evaluated before authorization. Unsafe requests without a valid token
can return 403 even when anonymous. Use valid CSRF to distinguish an anonymous
401 from an authenticated authorization 403. Authentication filters handle the
listed login/logout POSTs before request authorization; removing implicit form
login permit-all matchers does not block those POSTs.

Unmatched paths include GET `/api/v1/unknown`, GET `/api/v1/villages/1/extra`,
POST `/api/v1/villages/1/archive`, POST `/api/v1/auth/register`, `/actuator` discovery,
`/actuator/env`, nested health paths and paths adjacent to the allowlisted ones.
ADMINISTRATOR has no bypass. HEAD/OPTIONS and other methods are not implicitly
authorized by a GET rule; any future protocol/CORS requirement needs an explicit
policy. No wildcard API or Actuator grants are used.

Servlet ERROR dispatches can render the container's existing error handler.
This trusted server dispatch type cannot be set by a network client. Direct
requests to `/error` still meet the deny fallback. This exception prevents an
ordinary container error from being replaced by an authentication error; it does
not add a new public API or change the container's error response schema.

Local provisioning remains a trusted, opt-in startup operation with no HTTP
endpoint. UserDetailsService must also work before a user is authenticated. Neither
is incorrectly assigned an end-user role guard that would break startup/login.
They remain outside the request matrix; provisioning is disabled by default and
cannot alter existing users.

## Future permissions: proposed only, not implemented

Every operation below is **deferred**. “Proposed” records an actor in the draft
use cases, not an approved grant. Unspecified sensitive permissions remain denied
until reviewed. No API/service operation is created to demonstrate these rows.

| Planned operation | Anonymous | CONTRIBUTOR | VERIFIER | ADMINISTRATOR | Ownership/state gaps | Source |
| --- | --- | --- | --- | --- | --- | --- |
| Composite related-resource details | Proposed public | Proposed public | Proposed public | Proposed public | Core village details and separate population history exist; broader composition deferred | UC-02 |
| History/heritage writes | Denied | Proposed actor | Proposed actor | Unspecified; deny | Verification/conflict policy unresolved | UC-07 |
| Agriculture/facility writes | Denied | Proposed actor | Unspecified; deny | Proposed actor | Final operation permissions unresolved | UC-08 |
| External geographic lookup | Denied unless future policy explicitly permits | Unresolved | Unresolved | Unresolved | User versus internal trigger and persistence workflow unresolved | UC-09 |
| Verify/reject other content submissions | Denied | Unspecified; deny | Proposed actor | Proposed actor | Population has its own explicit Phase 7 state machine; other modules deferred | UC-10 |
| Manage user roles | Denied | Denied | Denied | Proposed actor | Assignment restrictions and administrative boundaries unresolved | UC-11 |

Village create/update/delete now exist under the restrictive fallback above.
The proposed contributor/verifier actors in UC-03/04 do not override that fallback;
broader grants, ownership, deletion retention and review-state policy require
confirmation. Names are not made globally unique. No ownership or record-state authorization checks are claimed for nonexistent
operations. The only current identity condition is `/me` returning the principal
selected by Spring Security, not a client-supplied user ID. Phase 6 additionally
uses the stable account ID in the session principal for audit attribution; it
does not trust actor fields or re-resolve a potentially reused login name.

## Enforcement and future module integration

- `config/SecurityConfig` lists exact public GETs and exact authenticated GETs,
  retains session login/logout and CSRF, then denies unmatched requests. The
  existing AuthenticationEntryPoint and AccessDeniedHandler keep ProblemDetail
  401/403 responses without redirects or secret/internal details.
- `config/MethodSecurityConfig` enables Spring `@PreAuthorize` support.
  `AuthController.me` has `@PreAuthorize("isAuthenticated()")`, so its existing
  authentication requirement also applies through a Spring-managed proxy.
- Public governorate/village read services have no unnecessary role guard.
  VillageService.create, replace and delete each require hasRole('ADMINISTRATOR')
  at the actual transaction/service entry point, consistent with exact HTTP method
  and path rules. No new role hierarchy or custom authorization framework is added.
- SourceService and VillageSourceService guard all module operations with
  hasRole('ADMINISTRATOR'); AuditService.search has the same restriction. The
  internal audit writer requires an active business transaction and a persisted
  authenticated actor; it is not exposed as an API or given a public write grant.
- Future modules must first approve an operation/ownership/state policy, add the
  exact method/path rule, and guard the relevant **Spring-managed application
  service** with `@PreAuthorize` as needed. `hasRole('VERIFIER')` checks
  `ROLE_VERIFIER`; `hasAuthority('ROLE_VERIFIER')` is equivalent. Persist raw role
  names without a second ROLE_ prefix. Multiple roles grant only explicitly
  matched capabilities; ADMINISTRATOR is not a superclass of other roles.
- Method security guards annotated methods, not every unannotated method.
  Proxy interception is required; do not rely on self-invocation or constructing
  a secured service with `new`. Controllers must not be the sole boundary for a
  sensitive service. Future service tests must call the actual managed proxy.
- Obtain identity from the authenticated principal. Do not bind an owner/user ID
  or roles from a request and treat it as trusted. Ownership and record-state
  checks must be explicit, approved, module-owned and tested with the real model.

Authorities remain a **login-time snapshot** in the session. Database changes
are not refreshed on each request. Tests add a persisted role and prove that it
is absent from the existing session/proxy checks until logout and a new login.
There is no immediate revocation claim for roles or disabled status, no new role
management endpoint, and no changes to existing passwords or roles.

## Tests and limits of their evidence

- ApiExceptionHandlerTest preserves framework validation/protocol tests with a
  narrowly scoped **test-only** chain for `/test-input`, `/test-framework-missing`
  and `/test-role-check`. Production denies these paths. A test-only VERIFIER
  method exercises HTTP 200/403 for every role and a roleless account with valid
  CSRF; this verifies method-denial error translation, not a review permission.
- MethodAuthorizationTest imports the actual MethodSecurityConfig and calls
  test-only Spring-managed RoleAuthorizationProbe methods. It checks each role,
  no authorities, multiple roles, prefix mistakes, no admin hierarchy and direct
  denial by the real AuthController proxy. These capabilities have no production
  business meaning and are not deployed routes.
- AuthenticationFlowTest persists accounts/roles only in disposable PostgreSQL,
  performs real login and reuses its session authorities in those same proxied
  capability checks. It also exercises the real route allowlist, valid-CSRF
  denial, infrastructure access, internal error dispatch and role refresh behavior.
- Existing login, profile, logout, provisioning, public array responses and
  repository tests are retained. No new persistence writes reach the development
  database; fixtures use Testcontainers and transactional rollback. Existing
  repository tests remain read-only with provisioning explicitly disabled.
- Phase 5 adds VillageManagementTest with real persisted ADMINISTRATOR, CONTRIBUTOR,
  VERIFIER and roleless sessions exercising production writes and service proxies;
  see [Village API tests](villages.md) for the actual feature evidence. Earlier
  role-probe tests remain infrastructure tests rather than substituted coverage.

Use Java 21 and Docker Desktop. For tests that need no database:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21' # adjust as needed
.\mvnw.cmd '-Dtest=ApiExceptionHandlerTest,MethodAuthorizationTest' test
```

For persisted-role tests use `-Dtest=AuthenticationFlowTest`. Run the complete
suite with `.\mvnw.cmd test`; Phase 6 isolates even the original repository tests,
so no development credentials are needed and no migration is applied to that
database through tests. @ServiceConnection supplies disposable connections.
Flyway and security stay enabled. Runtime Docker still uses postgres:5432 and
host execution localhost:5433. Never clean development or remove its volumes.

Verification on 2026-10-18 with Java 21.0.6:

| Actual command | Result |
| --- | --- |
| `.\mvnw.cmd -o test` before edits | 38 tests, 0 failures/errors/skips |
| `.\mvnw.cmd -o '-Dtest=ApiExceptionHandlerTest,MethodAuthorizationTest,AuthenticationFlowTest' test` | 49 tests passed before the last five infrastructure cases were added |
| Final `.\mvnw.cmd -o test` | **59 tests, 0 failures, 0 errors, 0 skipped** |

The final total is 20 MVC tests, 7 method-authorization tests, 27 isolated
authentication/authorization integration tests and 5 remaining existing tests.
The first full attempt after adding error-dispatch coverage failed test
compilation because MockMvcRequestBuilders does not offer dispatcherType() in
this installed version. The fixture now sets the dispatcher through a request
post-processor; the complete rerun above passed. No security or tests were
disabled. Docker/JVM access required execution outside the desktop sandbox;
there is no remaining environment blocker. Test logs remain under ignored target/;
existing DB credentials were read into the process without displaying them.
`git diff --check` passed. Manual Apidog checks, non-test account changes,
application rebuild and deployment were not executed automatically.

## Manual Apidog checks on real production routes

Manually rebuild the app when ready; it is not deployed automatically. Use the
existing local account without enabling provisioning or changing roles. Set
baseUrl=http://localhost:8080 and retain the same host's cookie jar throughout.

1. With an empty cookie jar, GET `/api/v1/governorates` and `/api/v1/villages`:
   200 JSON arrays, possibly empty. GET `/api/v1/auth/me` and `/actuator/health`:
   401 ProblemDetail.
2. GET `/api/v1/auth/csrf`: 200; retain JSESSIONID and the returned token. POST
   `/api/v1/auth/login` as x-www-form-urlencoded username/password with header
   X-CSRF-TOKEN holding that token: 200 safe profile. Retain the changed cookie.
3. GET `/api/v1/auth/me`: 200 with your username/roles. GET `/actuator/health`
   and `/actuator/info`: 200 with an available, healthy local environment.
4. GET `/api/v1/unknown`, `/api/v1/villages/1/extra` or `/actuator/env` with the session:
   403 ProblemDetail, including for an existing ADMINISTRATOR account. These
   are blocked paths. GET `/api/v1/villages/{id}` itself is now public and returns
   200 or 404 under Phase 5.
5. GET `/api/v1/auth/csrf` again to refresh the post-login token. POST
   `/api/v1/villages/1/archive` with that token and session: 403 from authorization.
   This is an unimplemented path, not an archive feature. Without a token the
   request also returns 403, so that variant does not prove authorization.
6. In a separate empty cookie jar, obtain an anonymous CSRF token/session and
   send that same POST with valid CSRF: 401. An authenticated GET to a blocked
   path is another way to demonstrate authorization 403 without CSRF ambiguity.
7. POST `/api/v1/auth/logout` with the authenticated session and its fresh token:
   204. GET `/api/v1/auth/me` afterward: 401. The public GETs still return 200.

The security error contract remains `{type, title, status, detail, instance}`;
for authenticated denial, title is Forbidden, status is 403, and detail remains
`Access denied or CSRF token missing or invalid.`. Cache-Control includes no-store.
Phase 5 now offers real role-specific checks: a valid-CSRF village POST is allowed
for ADMINISTRATOR and denied for CONTRIBUTOR/VERIFIER/roleless accounts. Follow the
synthetic end-to-end walkthrough in [Village API](villages.md) rather than changing
an existing contributor's roles. The isolated role probes still have no business
meaning; production role grants are the explicit operation matrix above, including
the separate provisional Phase 7 ownership and review rules.

## Deferred work

Final broader business-role grants, ownership, self-review/state restrictions, role
administration and immediate session revocation remain unresolved until their
features and policies exist. Population now has the explicitly provisional Phase 7
ownership/state/self-review rules above; this does not grant writes to other modules.
Broader source visibility, review for other content, additional audit coverage/retention,
frontend work, new auth mechanisms and permissive CORS are outside this phase.
The current applicable authorization work is implemented; future business
authorization is not claimed complete.
