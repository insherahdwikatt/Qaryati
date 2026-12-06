# ADR-007: Explainable Content-Based Village Recommendation Engine

- Status: Implemented on `Meera`
- Date: 2026-12-06

## Context

Qaryati stores curated, source-backed Palestinian village information across seven core domains (geography, population, history, heritage, economy, facilities, and governorate identity). Many villages have partial evidence coverage because documentation is ongoing and independent approval is required before evidence becomes public.

Users exploring a village benefit from discovering similar villages ("قرى مشابهة") without relying on external paid AI APIs, LLMs, or user-tracking behavioral datasets. The recommendation algorithm must be deterministic, transparent, resistant to missing data distortions, and strictly isolated from pending, rejected, unmanaged legacy, and synthetic demonstration data.

## Considered Options

| Option | Pros | Cons |
| --- | --- | --- |
| **Deterministic weighted multi-strategy content similarity over bulk SQL CTEs** | Zero external dependencies; 100% explainable dimension scores; explicit missing-value handling; single DB round-trip; full unit testability | Linear scoring pass `O(V · F)` over visible villages; weights are domain-calibrated rather than learned |
| Collaborative filtering / user-click signals | Adapts to user behavior | Cold-start problem; no user interaction telemetry; privacy concerns; weak explainability |
| External LLM / embedding API | Rich semantic matching on free text | Paid API/key management; non-deterministic; latency and availability risk; hallucination hazard |
| Per-village JPA repository queries | Reuses existing JPA repositories | Severe N+1 query overhead (`O(V)` round trips); poor scalability |

## Decision

1. **Dedicated modular package `com.qaryati.recommendation`** with clear separation:
   - `RecommendationController` (`GET /api/v1/villages/{villageId}/recommendations?limit=5`, public, explicit route allowlist, validated `villageId > 0`, `1 <= limit <= 20`).
   - `RecommendationService` (`@Transactional(readOnly = true)`).
   - `RecommendationRepository` executing **one** parameterized native SQL query with PostgreSQL CTEs (`economy`, `heritage`, `facilities`, `history`, `current_population`, `latest_population`) and `PublicVillageVisibility.SQL`.
   - `RecommendationScorer` (pure, persistence-free orchestration) injecting ordered `SimilarityDimensionStrategy` beans (Strategy Pattern).
2. **Seven independent similarity strategies** (base weights summing to `1.00`):
   - `GeographicDistanceSimilarityStrategy` (`0.25`): Haversine distance (`R = 6371.0088 km`) with exponential decay `exp(-d / 25.0)`.
   - `EconomicActivitySimilarityStrategy` (`0.20`): Jaccard similarity over normalized distinct approved `activity_type` tokens.
   - `CulturalHeritageSimilarityStrategy` (`0.15`): Jaccard similarity over normalized distinct approved `item_type` tokens.
   - `HistoricalCharacteristicsSimilarityStrategy` (`0.15`): Jaccard similarity over normalized distinct approved `entry_type` tokens.
   - `PublicFacilitySimilarityStrategy` (`0.10`): Jaccard similarity over normalized distinct approved `facility_type` tokens.
   - `PopulationSimilarityStrategy` (`0.10`): Ratio similarity `min / max` only when both villages have unambiguous non-superseded approved latest counts within a 5-year reference window **and** compatible `comparisonContext` strings (exact stripped match, or exact match after boundary-safe abstraction of each village's own primary Arabic/English name with non-empty shared methodology text remaining). Contexts that still differ are conservatively marked non-comparable without claiming semantic equivalence or methodological difference.
   - `LandAreaSimilarityStrategy` (`0.05`): Ratio similarity `min / max` over positive documented `land_area_km2`.
3. **Strict missing-data and evidence-integrity rules**:
   - Category tokens are normalized via `CategoryNormalizer` (`trim`, `lowercase`, collapse spaces/hyphens/underscores) so cross-governorate records such as `"Archaeological site"` and `"ARCHAEOLOGICAL_SITE"` match consistently without mutating stored values.
   - Missing attributes and empty category sets return `comparable = false, score = null`. Missing data is **never** coerced to zero, and two empty sets are **never** treated as similarity.
   - Competing approved population claims (differing values or comparison contexts in the latest year) make the population dimension non-comparable rather than silently picking a canonical winner (ADR-005).
   - Effective weights are re-normalized strictly across comparable dimensions: `effectiveWeight_i = baseWeight_i / sum(comparable baseWeights)`.
   - Candidates failing the minimum evidence threshold (`comparableDimensions < 2` or `evidenceCoverage < 0.25`) or scoring `0.0` are excluded from recommendations, and exclusion counts are reported transparently.
4. **Deterministic ranking & tie-breaking**:
   - `similarityScore DESC`, `evidenceCoverage DESC`, `distanceKm ASC NULLS LAST`, `villageId ASC`.
   - Self-recommendation is strictly prevented; the synthetic demo village is excluded both as target (`404`) and as candidate.
5. **No response caching (deliberate trade-off)**:
   - Recommendation outputs depend on approved evidence across six modules (`villages`, `population_records`, `history_entries`, `heritage_items`, `economic_activities`, `facilities`). Caching recommendations without cross-module invalidation hooks would serve stale results immediately after evidence approvals or village updates, whereas adding eviction callbacks across every write service would tightly couple content modules to analytics. Given single-query bulk SQL latency (measured in milliseconds on representative datasets), uncached read-only execution is preferred until catalog scale justifies event-driven invalidation.

## Consequences

- Every recommendation is fully auditable down to individual dimension scores, effective re-normalized weights, shared categories, and human-readable explanations.
- No Flyway schema migration or external dependency is required.
- Scores are explicitly presented as content-based overlap indexes, never as probabilities or factual guarantees.
- Conservative population context matching prevents silently comparing incompatible measures (such as households vs. usual resident persons) and avoids false rejections caused solely by differing locality names, at the cost of conservatively excluding populations whose contexts differ in language or embed village-specific census codes until standardized.
- As the village catalog grows to tens of thousands of rows, pre-filtering candidates by bounding box or introducing materialized feature views can extend this architecture without changing the public API contract or strategy interfaces.
