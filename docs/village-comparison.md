# Smart Village Comparison

## 1. Objectives & Business Value

The **Smart Village Comparison** feature enables users to select between **2 and 4** Palestinian villages and inspect a structured side-by-side comparison covering governorate affiliation, geography, elevation, land area, approved population records, historical coverage, cultural heritage, economic activities, public facilities, and data coverage percentages, alongside rigorously guarded derived insights.

## 2. Architecture

Implemented in `com.qaryati.comparison`:
- `VillageComparisonController`: Public `GET /api/v1/villages/compare?ids=1,2,3`, bound to `@Valid @ModelAttribute VillageCompareRequest` with `@DistinctVillageIds`.
- `VillageComparisonService`: Read-only transactional coordinator verifying all requested IDs resolve to publicly visible villages and preserving requested village ordering.
- `VillageComparisonRepository`: Parameterized bulk `NamedParameterJdbcTemplate` queries using `WHERE village_id IN (:ids)` (**7** fixed queries when at least one requested village is visible — base villages+governorates, total approved population counts, effective non-superseded population claims+sources, approved history, approved heritage, approved economy, approved facilities — or **1** query on early return when none match; zero N+1 queries regardless of 2–4 villages).
- `VillageComparisonCalculator`: Pure, persistence-free analytics component reusing `DataQualityCalculator`, `GeoDistance`, and `CategoryNormalizer`.

See [ADR-008](adr/ADR-008-village-comparison-and-competing-evidence.md) for design decisions and trade-offs.

## 3. Domain Rules & Derived Insights

### 3.1 Respecting Population Evidence (ADR-005)

- Only workflow-managed `APPROVED` population claims without an `APPROVED` correction successor (`effectiveClaims`) are analyzed for demographic summaries.
- Competing approved claims for the same reference year (differing counts or differing `comparisonContext` values) are **never** silently averaged or resolved into a single canonical figure:
  - `latestStatus = "COMPETING_CLAIMS"`, `latestUnambiguousValue = null`, `latestMinValue` and `latestMaxValue` preserved, and every effective claim returned with its minimal public source reference (`id`, `title`, `sourceType`, `publicationDate`) and `comparisonContext`.
- Corroborating claims (same year, same context, identical count across multiple sources) are treated as `SINGLE_CLAIM` consistent with ADR-005.

### 3.2 Derived Insights & Comparability Guards

| Derived Insight | Computed Only When | Non-Comparable Statuses |
| --- | --- | --- |
| **Pairwise geographic distance** | Both villages in the pair have valid `(latitude, longitude)` (Haversine `R = 6371.0088 km`) | `comparable = false`, `distanceKm = null` |
| **Population density (indicative persons/km²)** | Indicative ratio computed only when `landAreaKm2 > 0` **and** `latestStatus == SINGLE_CLAIM`; explicitly flagged `comparable = false`, `boundaryAndPeriodVerified = false`, `status = "INDICATIVE_UNVERIFIED_ALIGNMENT"` with a mandatory `limitation` explaining that `villages.land_area_km2` has no stored reference year or boundary definition | `MISSING_POPULATION`, `COMPETING_POPULATION_CLAIMS`, `MISSING_LAND_AREA` (`densityPerKm2 = null`) |
| **Population growth (% and absolute)** | Exactly one `comparisonContext` spans `>= 2` distinct reference years with unambiguous counts per year and baseline `> 0` | `INSUFFICIENT_HISTORY`, `INCOMPARABLE_CONTEXTS`, `COMPETING_CLAIMS`, `ZERO_BASELINE` |
| **Shared characteristics** | Exact intersection of normalized categories across all selected villages (empty if any village has none) | Empty list |
| **Data coverage spread** | Computed directly via `DataQualityCalculator` across all 6 coverage dimensions | Always available for visible villages |

### 3.3 Complexity & Performance

Let $k \in \{2, 3, 4\}$ be the number of selected villages and $m$ the approved records belonging to those $k$ villages:
- **Database queries:** **7** fixed indexed `IN (:ids)` queries for 2–4 visible villages (**1** query on early return when no requested IDs are visible) — $O(m)$ total rows read, independent of catalog size. Verified programmatically in `VillageComparisonRepositoryQueryCountTest`.
- **Pairwise distances:** $\binom{k}{2} \le 6$ Haversine calculations ($O(k^2)$).
- **Overall time & space:** $O(m + k^2)$.
- **Measured representative evaluation (`AnalyticsScalePerformanceTest`, 2026-12-06):** Against a disposable PostgreSQL 17.11 Testcontainers instance populated with 200 synthetic villages and 1,000 approved evidence rows (3 warm-up calls, 10 measured calls in a rolled-back transaction), a 4-village `VillageComparisonService.compare(...)` call averaged **12.08 ms**. This is a local Testcontainers service measurement, not a production capacity benchmark. See `perf/analytics-read.js` for HTTP load testing with k6.

## 4. REST API Contract

### Endpoint

`GET /api/v1/villages/compare?ids=1,2,3`

- **Authorization:** Public (`permitAll()` for `GET` only; unsafe methods denied).
- **Validation:**
  - `ids` is required (`@NotNull`), must contain between `2` and `4` IDs (`@Size(min = 2, max = 4)`), every ID must be `@Positive`, and all IDs must be distinct (`@DistinctVillageIds`).
  - Supports both comma-separated (`?ids=1,2,3`) and repeated (`?ids=1&ids=2&ids=3`) query syntax.

### Error Handling (`application/problem+json`)

- `400 Bad Request`: missing `ids`, fewer than 2 or more than 4 IDs, duplicate IDs, non-positive IDs, or non-numeric values.
- `404 Not Found`: any requested ID does not exist or refers to the synthetic demonstration village.

## 5. Security & Privacy

- Only approved workflow-managed records are retrieved; pending, rejected, and legacy records are excluded.
- Source references include only public fields (`id`, `title`, `sourceType`, `publicationDate`); restricted URLs, private methodology `notes`, actor IDs, and review `decision_reason` fields are never selected or serialized.

## 6. Testing Strategy

- **Unit tests** (`VillageComparisonCalculatorTest`, `VillageComparisonRepositoryQueryCountTest`): full multi-village comparison, Haversine pairwise distances, indicative density boundary/period caveat flags (`comparable = false`, `boundaryAndPeriodVerified = false`, `status = INDICATIVE_UNVERIFIED_ALIGNMENT`), same-context growth, competing claims preservation (`latestUnambiguousValue == null`), incompatible comparison contexts, zero baseline, safe null handling, and exact repository SQL query-count verification (`7` queries for 2 or 4 visible villages, `1` query when none match).
- **PostgreSQL Testcontainers integration tests** (`VillageComparisonIntegrationTest`): real database execution with superseded revisions, competing claims, pending/legacy exclusion, private note & URL non-leakage, input validation (`400`), unknown & synthetic demo village rejection (`404`), and authorization behavior.

## 7. Limitations

- Comparing more than 4 villages in a single request is intentionally disallowed to keep responses bounded and side-by-side UI readable.
- Population growth requires exact string equality on `comparisonContext` (consistent with ADR-005); semantically equivalent contexts phrased differently are conservatively marked `INCOMPARABLE_CONTEXTS` rather than guessed equivalent.
- **Population density boundary & period limitation:** Under schema `V1`–`V8`, `villages.land_area_km2` does not carry a reference year or geographic boundary definition (e.g., historic village lands vs. built-up locality vs. PCBS census boundary). Therefore, any computed `densityPerKm2` is explicitly labeled `INDICATIVE_UNVERIFIED_ALIGNMENT` with `comparable = false`, `boundaryAndPeriodVerified = false`, and an explicit limitation message in both API JSON and UI rather than presented as verified demographic density.
