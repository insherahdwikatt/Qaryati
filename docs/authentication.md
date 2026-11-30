# Phase 3 authentication

Qaryati uses database-backed usernames and roles, BCrypt (cost 12) and Spring
Security HTTP sessions. See [ADR-003](adr/ADR-003-session-authentication.md) for
the decision and trade-offs. HTTP Basic and the generated in-memory development
account are replaced. Do not send Basic credentials: retain the session cookie.

## API contract

| Method and path | Access/input | Result |
| --- | --- | --- |
| GET `/api/v1/auth/csrf` | Public; retain JSESSIONID cookie | 200 `{headerName, parameterName, token}` |
| POST `/api/v1/auth/login` | CSRF token + cookie; form-urlencoded `username`, `password` | 200 `{username, roles}` and authenticated session |
| GET `/api/v1/auth/me` | Authenticated session | 200 `{username, roles}` |
| POST `/api/v1/auth/logout` | CSRF token + cookie | 204, session invalidated, cookie expired |
| POST `/api/v1/auth/register` | Public with valid CSRF token; JSON username and password | 201 `{username, roles}` |

GET `/api/v1/governorates` and GET `/api/v1/villages` remain public and return
their existing JSON arrays. Phase 4 explicitly permits authenticated GETs to
`/api/v1/auth/me`, `/actuator/health` and `/actuator/info`, and denies unmatched
routes even for ADMINISTRATOR. See [authorization](authorization.md) for the
permissions matrix and the distinction between implemented and planned policy.
Phase 5 also permits public village details/search and ADMINISTRATOR-only village
writes with CSRF, under a documented provisional fallback; see [Village API](villages.md).
Phase 6 adds administrator-only source/provenance operations and audit reads;
the session principal now retains a stable persisted account ID for attribution.
Authentication, CSRF and the existing profile response fields remain unchanged.
Public user registration is supported through POST /api/v1/auth/register. Newly registered users receive the CONTRIBUTOR role. Public user-administration and role-management routes are not supported. Login and logout are handled
by Spring Security filters, not business controllers. GET on a login path is not
an HTML login page.

Username matching is case-sensitive. As with Spring's form filter, surrounding
ASCII whitespace in usernames is trimmed; passwords are never trimmed. Password
input must be nonempty and at most **72 UTF-8 bytes**, BCrypt's actual bound (not
72 characters). Both provisioning and login reject longer input before hashing
or verification. Empty/blank usernames, missing passwords, duplicate credential
fields, query-string parameters, and fields other than username/password/_csrf
return 400 with structured validation errors. Credentials belong in the form
body, never a URL. JSON login returns 415 when the request has valid CSRF.
No arbitrary password-complexity or field-length rules were inferred from the
course baseline.

Successful login and `/me` return only a DTO, for example:

```json
{"username":"local-contributor","roles":["CONTRIBUTOR"]}
```

Roles come from `roles` joined through `user_roles`; authorities receive Spring's
`ROLE_` prefix internally, while the DTO returns persisted role names. Role data
from clients is rejected. Nullable legacy account statuses are treated as
disabled, and accounts with no hash cannot authenticate. Passwords/hashes are
never returned or included in entity string representations.

## Errors

Filter errors now use the same RFC 9457 contract as MVC errors:

```json
{
  "type":"about:blank",
  "title":"Unauthorized",
  "status":401,
  "detail":"Invalid credentials.",
  "instance":"/api/v1/auth/login"
}
```

Unknown username, incorrect password and disabled account have equivalent
client-facing 401 responses. Anonymous `/me` returns 401 with detail
`Authentication is required.`. Denied requests, including missing/invalid CSRF,
return 403 with detail `Access denied or CSRF token missing or invalid.`.
Unsafe anonymous requests can therefore return 403 before authentication runs.
There are no HTML redirects or Basic challenges for session authentication;
`WWW-Authenticate: Basic` is not applicable. Login 415 responses include
`Accept: application/x-www-form-urlencoded`. MVC protocol headers stay intact.
Security responses use `Cache-Control: no-store`; standard security headers also
prevent caching of authenticated profiles and token responses.

## Opt-in local account provisioning

Public self-registration is not required by the available specification. Start
the application once with these variables in its environment:

| Variable | Value/purpose |
| --- | --- |
| `QARYATI_PROVISION_ENABLED` | `true` to opt in; disabled by default |
| `QARYATI_PROVISION_USERNAME` | Local account username |
| `QARYATI_PROVISION_PASSWORD` | Secret from your local environment/secret store |
| `QARYATI_PROVISION_ROLE` | CONTRIBUTOR (default), VERIFIER, or ADMINISTRATOR |
| `QARYATI_SESSION_COOKIE_SECURE` | false for local HTTP; true for HTTPS deployment |
| `QARYATI_DB_URL` | Host: `jdbc:postgresql://localhost:5433/qaryati` |
| `QARYATI_DB_USERNAME` | `qaryati` in the existing local setup |
| `QARYATI_DB_PASSWORD` | Existing PostgreSQL credential |

Choose a strong unique local password. Do not paste it into commands, documents,
Git, request logs or exported/shared Apidog environments. In PowerShell, a local
prompt can populate the process environment without echoing the value:

```powershell
$credential = Get-Credential -UserName 'local-contributor' -Message 'Local Qaryati account'
$env:QARYATI_PROVISION_USERNAME = $credential.UserName
$env:QARYATI_PROVISION_PASSWORD = $credential.GetNetworkCredential().Password
$env:QARYATI_PROVISION_ENABLED = 'true'
$env:QARYATI_PROVISION_ROLE = 'CONTRIBUTOR'
```

For host startup, use Java 21, set the DB environment variables above, then run
`.\mvnw.cmd spring-boot:run`. Never rely on the application URL default (port 5432)
when connecting to this Compose database from the host.

For Docker, the Compose app forwards the provisioning variables and cookie flag.
With the local process environment set, run `docker compose up -d --build app`.
Inside Docker the database URL is `jdbc:postgresql://postgres:5432/qaryati`; Compose
already provides URL/username through SPRING_DATASOURCE_URL/USERNAME. The DB secret
is still supplied through QARYATI_DB_PASSWORD. Do not reset the database or remove
volumes. Existing schema V1 is reused unchanged; no authentication migration is
necessary.

Provisioning runs transactionally at startup. It creates only a new username and
its selected role if needed. Running it again leaves the existing password,
enabled status and roles untouched. It does not reset an account or grant an
existing user additional roles. Invalid settings fail startup with a generic
configuration error. A concurrent uniqueness conflict fails safely; rerun once
the other startup has completed. The database retains its unique constraints.

After the one-time run, remove QARYATI_PROVISION_PASSWORD and set
QARYATI_PROVISION_ENABLED=false in your environment/secret store, then restart
or recreate the app without provisioning enabled. For the PowerShell prompt:

```powershell
Remove-Item Env:QARYATI_PROVISION_PASSWORD
$env:QARYATI_PROVISION_ENABLED = 'false'
$credential = $null
```

Remove the secret from a one-time provisioning container by recreating that app
container with provisioning disabled, e.g. `docker compose up -d --force-recreate app`
after clearing the variable. Never use `down -v`. The persisted account remains.

## Exact Apidog flow

1. Provision an account as above and manually rebuild/start the app. Set `baseUrl`
   to `http://localhost:8080`. Enable Apidog's cookie jar for this host; use the
   same host name throughout and no Basic/Bearer authorization configuration.
2. GET `{{baseUrl}}/api/v1/auth/csrf`. Expect 200 and a response containing
   `headerName: X-CSRF-TOKEN`, `parameterName: _csrf`, and a token. Retain the
   JSESSIONID cookie and store the token in a private local `csrfToken` variable.
3. POST `{{baseUrl}}/api/v1/auth/login` with body type **x-www-form-urlencoded**:
   `username` = provisioned username, `password` = private local account secret.
   Add header `X-CSRF-TOKEN: {{csrfToken}}`. Expect 200 with username and roles.
   Retain the updated JSESSIONID cookie (session fixation protection changes its
   identifier). Do not put credentials in query parameters or JSON.
4. GET `{{baseUrl}}/api/v1/auth/me` using the cookie jar. Expect 200 with the same
   safe profile. No password or hash is present.
5. GET `/api/v1/auth/csrf` again with the authenticated cookie, updating csrfToken.
   Login rotates CSRF state; the pre-login token is no longer valid.
6. POST `/api/v1/auth/logout`, using the cookie jar and the fresh CSRF header.
   Expect 204 with no body and an expired JSESSIONID cookie. GET `/auth/logout`
   is not a logout action; always use POST on the full `/api/v1` path.
7. GET `/api/v1/auth/me` again. Expect 401 ProblemDetail. Public collection GETs
   still return 200. Obtain a new CSRF token/cookie before logging in again.
8. For negative checks, use a fresh anonymous token/cookie: wrong password or an
   unknown account returns identical 401 `Invalid credentials.`. Omitting CSRF
   from login/logout returns 403. A password over 72 UTF-8 bytes or a `roles`
   form field returns 400. Do not disable security to test these cases.

## Tests and isolation

With Java 21 and Docker Desktop running:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Java\jdk-21' # adjust your Java 21 path
.\mvnw.cmd '-Dtest=AuthenticationFlowTest,ProvisioningRunnerTest' test
```

AuthenticationFlowTest uses PostgreSQL 17 via Testcontainers and @ServiceConnection.
Flyway applies the current migrations and Hibernate validates the actual schema in that disposable
database. All new account/role writes occur there; transactional fixtures roll
back. Real login uses the DAO provider and BCrypt, obtains a real CSRF token and
reuses the resulting session. No development data is cleaned or truncated.
Docker may need to pull postgres:17 and the Testcontainers Ryuk helper image.
Tests do not silently skip when Docker is unavailable.

For the full suite, run `.\mvnw.cmd test` with Java 21/Docker. As of Phase 6,
the two original repository tests also use disposable PostgreSQL; development
credentials are not required and migrations do not reach development through tests.
Flyway remains enabled. The Phase 2 MVC slice uses mocked services with
the real filter chain. Provisioning is explicitly disabled in authentication
integration tests and disabled by default for other runs; leave it disabled in
your test environment to avoid accidental local provisioning.

Verification on 2026-10-18 with Java 21.0.6:

- Unchanged baseline: `.\mvnw.cmd -o test` passed all 19 existing tests.
- After the security change: `.\mvnw.cmd -o '-Dtest=ApiExceptionHandlerTest' test`
  passed all 16 MVC regression tests.
- Initial focused authentication run:
  `.\mvnw.cmd -o '-Dtest=AuthenticationFlowTest,ProvisioningRunnerTest' test`
  passed 17 tests. Two additional safety cases were subsequently included in the
  complete run below.
- Final `.\mvnw.cmd -o test`: **38 tests, 0 failures, 0 errors, 0 skipped**
  (17 authentication integration cases, 2 provisioning-runner tests, 19 existing
  tests). Both Testcontainers and the existing read-only database tests ran.
- `docker compose config --quiet` and `git diff --check` passed.

Commands required execution outside the desktop sandbox for Docker and JVM
attachment access. There were no test failures or unresolved environmental
blockers in these Phase 3 runs. Logs were captured under ignored target/ and
only summaries displayed. Existing database credentials were read from the
running container into the process environment without printing them. Manual
Apidog checks, local account provisioning outside tests, app rebuild and deployment
were not performed automatically.

## Requirements mapping and limits

| Source | Phase 3 evidence |
| --- | --- |
| requirements.md FR-07 | Persisted identity and roles; authentication; business permission matrix and audit deferred |
| requirements.md API-01 | Versioned auth flow, validated form inputs, consistent filter errors and Apidog documentation |
| requirements.md NFR-01; ADR-002 | User module owns persistence and profile DTOs; existing shared security config extended |
| requirements.md NFR-02 | Adaptive one-way hashing, environment credentials, CSRF, fixation protection, safe cookies and errors |
| requirements.md NFR-03 | Isolated persistence-backed login/session tests and regression tests |
| database.md sections 4.1–4.3; V1 migration | Existing username identifier, users/roles mapping, nullable-status handling and database uniqueness |
| architecture.md sections 9, 11, 12; use-cases.md actors/cross-cutting rules | Authentication infrastructure, role vocabulary, error behavior and test evidence |

The baseline is a team working document; the original instructor specification
and rubric are unavailable, so full instructor compliance cannot be verified.
Role names were proposed in the baseline; using them here does not finalize
business permissions. This phase does not provide role management, user CRUD,
password reset, email verification, OAuth or MFA. Business writes were added in
Phase 5 and sources/provenance/audits in Phase 6; see their feature guides.
Phase 7 [population claims/review](population.md) reuse the same persisted account
principal, session cookie and CSRF rotation. Expected versions/ownership/self-review
are business checks; the authentication/profile/provisioning contract is unchanged.

Sessions expire after 30 minutes of inactivity and are lost on app restart.
Roles/status are a snapshot from login; administrative revocation and immediate
role/status propagation remain future work. There is no new CORS configuration
or rate limiter. Use HTTPS and set QARYATI_SESSION_COOKIE_SECURE=true for deployment;
do not log authentication request bodies, CSRF tokens or session cookies. Avoid
Spring Security TRACE, Hibernate bind-value logging and HTTP body tracing for
credential traffic. Multi-instance session storage is not implemented.

## Public User Registration

Endpoint: `POST /api/v1/auth/register`

Content-Type: `application/json`

### Request Example

    {
        "username": "new-contributor",
        "password": "ExamplePassword123!"
    }

### Successful Response (201 Created)

    {
        "username": "new-contributor",
        "roles": ["CONTRIBUTOR"]
    }

Registration creates an enabled user account but does
not automatically authenticate the user. The user must
log in through the existing authentication endpoint.

### Validation Rules

- Username length: 3–50 characters.
- Usernames support letters, numbers, dots, underscores
  and hyphens.
- Password length: 8–72 characters, with a maximum
  of 72 UTF-8 bytes.
- Duplicate usernames are rejected.
- Unsupported request fields are rejected.

### Error Responses

| Status | Reason |
| --- | --- |
| 400 | Invalid input or unsupported fields |
| 403 | Missing or invalid CSRF token |
| 409 | Username or data conflict |
| 415 | Unsupported content type |
| 429 | Rate limit exceeded |

### Security Decisions

- Passwords are hashed using BCrypt.
- Passwords and hashes are never returned.
- Registration assigns only the CONTRIBUTOR role.
- Clients cannot assign administrative privileges.
- CSRF protection remains enabled.
- Registration shares the login rate-limit bucket.
- Account creation runs inside a database transaction.
- Authentication responses use Cache-Control: no-store.

### Architecture

Registration follows the existing layered architecture:

- RegistrationController handles HTTP requests and responses.
- RegistrationRequest defines the input contract and validation.
- RegistrationService handles business rules and transactions.
- Repositories handle persistence.

This separation improves cohesion, maintainability and
testability while preserving the existing API contract.

### Integration Testing

RegistrationApiTest covers six scenarios:

1. Successful registration, password hashing and login.
2. Duplicate username rejection.
3. Short password rejection.
4. Privilege escalation prevention.
5. CSRF protection.
6. BCrypt UTF-8 byte-limit validation.

Tests use an isolated PostgreSQL Testcontainer.

Run the tests using:

    .\mvnw.cmd "-Dtest=RegistrationApiTest" test
