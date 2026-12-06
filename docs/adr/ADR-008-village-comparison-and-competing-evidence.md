# ADR-008: Multi-Village Comparison Preserving Competing Evidence

- Status: Implemented on `Meera`
- Date: 2026-12-06

## Context

Users, researchers, and students often want to compare multiple Palestinian villages side by side across geography, population history, heritage, economy, public facilities, and data documentation coverage.

Qaryati's population workflow (ADR-005) deliberately preserves competing source-backed claims, correction revision lineages (`supersedes_id`), reference years, and explicit `comparison_context` strings rather than promoting one canonical population number. A naive comparison feature that averaged conflicting counts, picked the highest ID, or computed growth across different boundary/measure contexts would violate core domain integrity.

## Decision

1. **Dedicated package `com.qaryati.comparison`** exposing public `GET /api/v1/villages/compare?ids=1,2,3`:
   - Explicit Bean Validation (`VillageCompareRequest` + `@DistinctVillageIds`) enforces 2 to 4 distinct positive integer IDs (`400 ProblemDetail` on missing, duplicate, non-positive, out-of-range, or malformed IDs).
   - Unknown or synthetic demonstration village IDs return `404 ResourceNotFoundException`.
   - Caller-supplied ID order is preserved in the response.
2. **Fixed-count bulk retrieval (`VillageComparisonRepository`)**:
   - Uses parameterized `NamedParameterJdbcTemplate` queries filtered by `WHERE village_id IN (:ids)`: **7** fixed small indexed queries total when at least one requested village is visible (`villages LEFT JOIN governorates`, total approved `population_records` count, effective non-superseded `population_records JOIN sources`, approved `history_entries`, approved `heritage_items`, approved `economic_activities`, approved `facilities`), or **1** query on early return when none match — constant $O(1)$ query count regardless of 2, 3, or 4 villages, avoiding N+1 queries and full-table scans.
   - Applies `PublicVillageVisibility.SQL` and `workflow_managed = true AND verification_status = 'APPROVED'` everywhere.
   - Excludes superseded population claims (`NOT EXISTS` approved successor) while retaining all non-superseded competing claims and exposing only minimal public source metadata (`id`, `title`, `sourceType`, `publicationDate` — never URLs, private notes, or review metadata).
3. **Reuse of `DataQualityCalculator`**:
   - Each compared village's 6-dimension data coverage is calculated directly via `DataQualityCalculator` so coverage numbers match `GET /api/v1/villages/{id}/data-quality` identically.
4. **Strict comparability guards on derived insights (`VillageComparisonCalculator`)**:
   - **Pairwise Haversine distances:** Computed for all unordered pairs `(i, j)` only when both villages have coordinates; missing pairs are explicitly flagged `comparable = false`.
   - **Population density:** Because schema `V1`–`V8` stores `villages.land_area_km2` without a reference year or geographic boundary definition, compatibility between documented land area and a dated population claim cannot be verified automatically. When `landAreaKm2 > 0` and `latestStatus == SINGLE_CLAIM`, the API returns an **indicative** ratio (`densityPerKm2`) while explicitly setting `comparable = false`, `boundaryAndPeriodVerified = false`, `status = "INDICATIVE_UNVERIFIED_ALIGNMENT"`, and a mandatory `limitation` warning. When competing claims exist or either value is missing, `densityPerKm2` is `null` (`COMPETING_POPULATION_CLAIMS`, `MISSING_POPULATION`, `MISSING_LAND_AREA`).
   - **Population growth:** Computed only when a single unambiguous `comparisonContext` spans at least two distinct reference years without competing differing values and with a non-zero baseline. Incompatible contexts, competing claims, insufficient history, or zero baselines are explicitly labeled (`INCOMPARABLE_CONTEXTS`, `COMPETING_CLAIMS`, `INSUFFICIENT_HISTORY`, `ZERO_BASELINE`).
   - **Shared categories:** Computed as the exact set intersection across all selected villages after `CategoryNormalizer` normalization; empty modules yield empty intersections.

## Consequences

- The comparison API upholds ADR-005 end-to-end: researchers see every approved competing population claim with its source and context instead of silently coerced numbers.
- No schema migration is needed, and the pure calculator (`VillageComparisonCalculator`) is fast and independently unit-testable.
- Derived insights may report non-comparable or indicative statuses when curated data uses differing boundary descriptions across decades or lacks area-boundary provenance; this transparency is intentional and academically sound. Establishing verified density compatibility in a future migration would require storing explicit land-area boundary and reference-year metadata on `villages` (or a sourced area-evidence table).
