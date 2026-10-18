# ADR-003: Database authentication with server-side sessions

- **Status:** Implemented for Phase 3; business permissions deferred to Phase 4
- **Date:** 2026-10-18
- **Decision makers:** Qaryati implementation; subject to team review

## Context

The requirements baseline (`docs/requirements.md`, FR-07, API-01, NFR-02/03)
requires authentication, safe credentials, documented API behavior and tests.
Neither the baseline nor ADR-001/002 specifies JWT, registration or a login
mechanism. The existing schema contains unique usernames, nullable password
hashes/statuses, named roles and a user_roles join table. Basic authentication
previously relied on Spring Boot's generated development account.

## Decision

Use Spring Security's standard username/password form filter and server-side HTTP
sessions. Login consumes form-urlencoded `username` and `password`; responses are
JSON rather than HTML redirects. The database UserDetailsService supplies BCrypt
hashes and persisted roles. BCrypt uses work factor 12 and a strict 72 UTF-8 byte
input ceiling. No new dependencies or schema migration are needed.

Use the existing proposed role names CONTRIBUTOR, VERIFIER, ADMINISTRATOR without
defining their business permissions yet. Only enabled=true accounts with a hash
may authenticate. Account identifiers are case-sensitive usernames; email is not
a login identifier. A safe profile contains username and role names only.

Keep CSRF protection on login, logout and other unsafe requests, Spring's session
fixation protection and context persistence. A public GET endpoint supplies the
masked CSRF token. Cookies are HttpOnly and SameSite=Lax. The inactivity timeout
is 30 minutes; Secure is configurable for local HTTP versus deployed HTTPS.

There is no requirement for public registration. An opt-in environment-controlled
startup provisioner creates a local enabled account with one documented role
(CONTRIBUTOR by default). Existing usernames are never modified, even when a new
password or more privileged role is supplied. Database uniqueness remains the
last line of defense; concurrent provisioning conflicts fail safely and can be
retried. No plaintext passwords are seeded in migrations.

## Alternatives considered

- Retaining HTTP Basic is simple, but clients resend credentials and cannot use
  server-side logout to terminate cached credentials reliably.
- JWT adds signing-key lifecycle, expiry and revocation concerns without a current
  requirement for independently verified tokens or distributed services.
- A custom JSON login controller would need to reproduce session strategy and
  security context persistence. The maintained filter already supplies these.

## Consequences and trade-offs

- Apidog and same-origin clients must retain the session cookie and acquire CSRF
  tokens before unsafe requests, refreshing the token after login/logout.
- The application remains one modular monolith. User persistence and profiles
  belong to `com.qaryati.user`; shared HTTP security configuration stays in config.
- Sessions are in memory and disappear on application restart. Multiple replicas
  would need a deliberate shared-session or affinity design.
- Roles and enabled status are checked at login; changes do not revoke already
  active sessions immediately. Role policy and administrative revocation remain
  future work. No business permissions are implied by the proposed role names.
- HTTPS with Secure cookies is required outside local HTTP development. No
  permissive CORS policy is introduced. Rate limiting, reset/recovery, MFA and
  identity-provider integration are not part of Phase 3.
- Filter errors now use the Phase 2 ProblemDetail contract. CSRF rejections remain
  403 even for an anonymous unsafe request; protected anonymous reads return 401.

## Validation

`AuthenticationFlowTest` runs real BCrypt/DAO authentication against disposable
PostgreSQL via Testcontainers, then reuses the resulting session. Tests exercise
CSRF rotation, logout, generic login failures, roles, validation and provisioning.
Phase 2 tests retain the production security filters with mocked services.

The original instructor specification is not present. This ADR records an
implementation choice, not an instructor-mandated authentication mechanism.
