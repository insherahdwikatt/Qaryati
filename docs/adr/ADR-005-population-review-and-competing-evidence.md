# ADR-005: Population review, revisions and competing evidence

- Status: Implemented for Phase 7; provisional workflow/visibility policy requires team confirmation
- Date: 2026-10-21

## Context

FR-03/07, UC-05/06/10 and database.md sections 3.6/7 require dated sourced population
history, permissions and preservation of conflicting evidence. They leave exact
review states, public visibility, duplicates and corrections open. V1 has year/date,
count, source, nullable actor/status and notes; it has no uniqueness preventing
competing sources. The original instructor specification is unavailable; full
compliance cannot be verified. This decision does not amend requirements.

## Decision

Keep the existing population table. V3 adds explicit review attribution, a version,
record citation, comparison context and a narrow revision relationship. Every new
claim starts PENDING. VERIFIER/ADMINISTRATOR may APPROVE or REJECT another user's
pending claim; rejection needs a nonblank reason. No administrator self-review
bypass exists. CONTRIBUTOR/ADMINISTRATOR may create, edit only their own pending
claims and correct only their own reviewed claims. VERIFIER alone cannot create.

Preserve year and optional exact date, deriving a missing year from the date.
Future observations are rejected as a provisional historical-observation policy;
projections need a separately approved model. No arbitrary INTEGER year lower
bound is added. Dates use PostgreSQL-compatible proleptic dates (minimum year
-4712). Counts use nonnegative signed BIGINT. New comparison_context is a stripped,
case-sensitive maximum 256-character identity describing boundary and measure.
It distinguishes, for example, resident persons from households or changed boundaries.
It is an explicit human assertion, not an ontology or automatic equivalence proof.

For BCE dates, derive/validate reference_year using V1's PostgreSQL historical
EXTRACT(YEAR) convention, mapping ISO proleptic date year0 to reference_year=-1.
Do not alter the existing consistency constraint or invalidate legacy BCE evidence.
Year-only INTEGER input retains its existing full storage domain, including zero.

Initial claim identity is village + effective year + exact date (or annual
precision) + source + comparison context. A PostgreSQL NULLS NOT DISTINCT partial
unique index includes revision for managed claims. Different sources coexist.
Candidate disagreements match village, temporal precision and explicit context,
have different sources/counts, and are returned as POTENTIAL_DISAGREEMENT requiring
context review. Different years/dates/contexts are separate observations. Do not
average, rank a winner, or silently resolve conflicting approved records.

Reviewed claims are immutable. A correction creates a linked next revision with
the same source and observation, a changed count/citation/private notes, PENDING
state and fresh review. Each reviewed claim has at most one successor. Further
corrections target the next reviewed revision, including a rejected one. Corrections
cannot mutate the predecessor or automatically replace public evidence. All approved
revisions remain visible with approved-parent lineage; there is no canonical value.
Original evidence/review history remains available to authorized readers. Public
lineage never exposes a rejected predecessor's ID. No population DELETE route exists.

All writes require trusted persisted identities. Edits, reviews and corrections
require an explicit expectedVersion. A row lock plus version comparison serializes
state checks; @Version is a further safeguard. Unique indexes protect concurrent
initial claims/successors. Stale/invalid state/duplicate writes return safe 409s.
No-op pending PUT leaves version/time/audit unchanged; a no-change correction is
409; repeated review is 409. Only committed outcomes are audited in the Phase 6
transaction, including CORRECT on the successor and APPROVE/REJECT decisions.

Anonymous/roleless readers see only managed APPROVED evidence through separate
public DTOs. Contributors additionally see their own claims; reviewers/admins
inspect all including quarantined legacy rows. Visibility is applied in the DB
before pagination/counting and on detail/conflict anchor and alternatives. Private
notes, reviewer identities/reasons, versions and audit fields are structurally absent
from public DTOs. Approved evidence deliberately publishes a minimal source reference
(id/title/type/publication date) and record-specific citation/context. Full source
CRUD/metadata permissions stay unchanged. A role-guarded, paginated source-reference
lookup exposes only those four selection fields to C/V/A; population uses that
module's limited DTO port instead of its repositories or admin-only service.

Legacy rows retain all original evidence and created_by, copy the former status to
legacy_verification_status, become LEGACY_UNREVIEWED and workflow_managed=false.
No old row is automatically approved, deduplicated, attributed or exposed publicly.
They remain inspectable by reviewers/admins (and their existing attributed contributor
if known) and cannot enter this review/edit workflow
without a separate future attribution policy. Partial uniqueness excludes legacy
rows so existing duplicates/dates/null actors cannot break migration.

## Alternatives and consequences

A village/year unique key would destroy competing sources. In-place reopening of
approved claims would hide reviewed evidence. Destructive deletion, automatic winner
selection, projections and a generic workflow/claims framework add unjustified scope.
This small state machine and revisions preserve evidence, at the cost of showing
multiple approved revisions and requiring human interpretation. Text context can
under-detect semantic disagreements; the API never claims definitive equivalence.

Population owns transactions and depends on village existence, limited source
reference, user identity and audit service ports. No reverse dependency or new library
is added. Existing source/village FKs continue blocking deletion, including legacy
and rejected evidence. V1/V2 remain unchanged. Audit outages intentionally block writes.
Private methodology notes are omitted from snapshots but notes-only edits list the
changed field; selected review reasons remain restricted audit information.

## Verification

Disposable PostgreSQL tests exercise real persisted accounts/sessions/CSRF, public
DTOs, ownership, self-review, transitions, comparisons, expected versions, concurrent
creates/decisions/edits/corrections, source/village deletion safety, atomic flush/commit
failure and outer rollback. A real V2-to-V3 migration test preserves duplicate legacy
evidence with missing actors and pre-existing APPROVED text without public approval.
