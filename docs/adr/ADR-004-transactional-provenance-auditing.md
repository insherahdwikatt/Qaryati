# ADR-004: Explicit provenance and same-transaction audit persistence

- **Status:** Implemented for Phase 6; source visibility/write policy subject to confirmation
- **Date:** 2026-10-20
- **Decision makers:** Qaryati implementation; subject to team review

## Context

FR-07 and database.md section 7 require provenance and atomic recording of
important changes. V1 already contains sources and audit_logs but no village-level
association. There is no local implementation from another branch to integrate.
The original instructor specification is unavailable; this is an implementation
decision, not a claimed instructor-prescribed architecture.

## Decision

Reuse V1 tables. Add village_sources in forward-only V2 with a stable generated
association ID, unique village/source pair, optional contextual citation and
non-cascading FKs. Keep the association in village, source persistence in source,
and history persistence in audit. Communicate through services/DTOs rather than
cross-module repositories. Dependency direction remains acyclic:
village -> source/audit; source -> audit; audit -> user identity.

Write explicit successful-change events inside existing business transactions.
AuditService requires the caller transaction and flushes its insert. Audit failure
is fatal to the business mutation. The service transaction commits before a
controller returns success, so commit-time failures cannot leave an acknowledged
success. Before/after scalar maps are explicitly selected; URL values are omitted
from source audit snapshots while URL changes remain identified by field name.

Keep stable account IDs in the existing server-session principal, without changing
the authentication mechanism or profile response. Audit records use this ID and a
login-name snapshot, not a client actor field or a mutable username lookup.
Existing opt-in provisioning is not intercepted or forced to invent an actor.

Serialize conflicting target mutations using row locks; association changes lock
the village first. Retain database FKs/uniqueness as final safeguards. Identical
PUTs and already-absent unlinks emit no event. Target deletion leaves history
because audit targets have no FK cascade.

Until policy is confirmed, use ADMINISTRATOR for source metadata reads/writes,
provenance reads/writes and audit reads. Public village reads are unchanged. There
is no public audit mutation API or blanket admin bypass.

## Alternatives considered

- Asynchronous or after-commit listeners could acknowledge a business mutation
  without its required history and were rejected.
- A generic entity/request interceptor could capture credentials, duplicate events
  or obscure operation semantics. Small explicit service calls are easier to review.
- A composite association PK is sufficient for uniqueness but does not fit V1's
  single entity_id audit target as naturally as a stable generated association ID.
- Cascade/soft deletion would either lose evidence or introduce retention semantics
  not required by the current design. Non-cascading FK rejection is retained.

## Consequences

Audit outages block audited writes by design; business data and history roll back
together. Row locks serialize same-target writes and same-village links. Auditing
adds synchronous persistence cost; no throughput improvement is claimed. No-op
updates create no history or village updated_at bump. Sequence gaps after rollback
are normal. Metadata links are village-level provenance, not field verification.

Application history is not cryptographically tamper-proof and privileged database
operators can alter it. Future system/background writers need explicit identity
policy, and broader source visibility/write roles require confirmation. Source
URLs are never fetched by validation. User role/status snapshots still refresh
only at login. All DB tests use disposable PostgreSQL so V2 is not applied to
development by the test suite.

## Validation

Real persisted-user/session tests cover lifecycle, exact event content, no-op and
concurrent links, all source references, preserved target-deletion history and
denied access. Immediate and deferred PostgreSQL audit-failure triggers plus an
outer rollback verify transaction guarantees. Existing village/auth/error tests
remain part of the complete suite.
