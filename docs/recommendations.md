# Smart Village Recommendation Engine

## 1. Objectives & Business Value

The **Smart Village Recommendation Engine** helps visitors, students, and researchers discover Palestinian villages that share meaningful geographic, economic, cultural, historical, demographic, and institutional characteristics with a village they are viewing (`"قرى مشابهة"`).

Rather than relying on paid external AI APIs, LLMs, or behavioral tracking datasets, the engine extracts structured, deterministic, and fully explainable insights directly from Qaryati's existing approved village evidence.

## 2. Architecture

The feature is isolated in `com.qaryati.recommendation`, with pure geometry and category-token normalization shared in `com.qaryati.shared`:

```mermaid
flowchart LR
    UI["VillageDetails UI (VillageRecommendations.jsx)"] --> CTRL["RecommendationController<br/>GET /api/v1/villages/{villageId}/recommendations"]
    CTRL --> SVC["RecommendationService<br/>@Transactional(readOnly = true)"]
    SVC --> REPO["RecommendationRepository<br/>1 CTE bulk SQL query"]
    SVC --> SCORER["RecommendationScorer<br/>Weight renormalization & ranking"]
    SCORER --> STRAT["7 SimilarityDimensionStrategy beans<br/>(Strategy Pattern)"]
    REPO --> DB[(PostgreSQL 17)]
```

Key components:
- `RecommendationController`: Validates `@Positive Long villageId` and `limit` (`1..20`, default `5`).
- `RecommendationService`: Executes one bulk read, resolves the target village (or throws `ResourceNotFoundException` if missing or synthetic demo), and delegates scoring.
- `RecommendationRepository`: Uses a single native PostgreSQL query with CTEs (`economy`, `heritage`, `facilities`, `history`, `current_population`, `latest_population`) and `PublicVillageVisibility.SQL` to avoid N+1 queries.
- `SimilarityDimensionStrategy` (Strategy Pattern) + 7 `@Order`-annotated implementations:
  1. `GeographicDistanceSimilarityStrategy`
  2. `EconomicActivitySimilarityStrategy`
  3. `CulturalHeritageSimilarityStrategy`
  4. `HistoricalCharacteristicsSimilarityStrategy`
  5. `PublicFacilitySimilarityStrategy`
  6. `PopulationSimilarityStrategy`
  7. `LandAreaSimilarityStrategy`
- `RecommendationScorer`: Pure, persistence-free scoring engine that combines strategy evaluations, re-normalizes weights over comparable dimensions, enforces minimum evidence thresholds, and sorts deterministically.

See [ADR-007](adr/ADR-007-content-based-recommendation-engine.md) for architectural rationale and caching trade-offs.

## 3. Similarity Algorithm

### 3.1 Dimensions & Base Weights

| Dimension Key | Base Weight | Metric | Comparability Rule |
| --- | ---: | --- | --- |
| `geographicDistance` | `0.25` | Haversine distance (`R = 6371.0088 km`), exponential decay `exp(-d / 25.0)` | Both villages have valid `(latitude, longitude)` |
| `economicActivities` | `0.20` | Jaccard `|A ∩ B| / |A ∪ B|` over normalized `activity_type` sets | Both sets are non-empty |
| `culturalHeritage` | `0.15` | Jaccard over normalized `item_type` sets | Both sets are non-empty |
| `historicalCharacteristics` | `0.15` | Jaccard over normalized `entry_type` sets | Both sets are non-empty |
| `publicFacilities` | `0.10` | Jaccard over normalized `facility_type` sets | Both sets are non-empty |
| `population` | `0.10` | Ratio `min(p1, p2) / max(p1, p2)` (`1.0` if both `0`) | Both have unambiguous non-superseded approved latest claims within `<= 5` reference years **and** compatible `comparisonContext` (see §3.3) |
| `landArea` | `0.05` | Ratio `min(a1, a2) / max(a1, a2)` | Both have positive `land_area_km2` |

### 3.2 Category Normalization

`CategoryNormalizer` strips whitespace, folds case (`Locale.ROOT`), and collapses whitespace/hyphens/underscores to `_` so real curated variations across governorates (such as `"Archaeological site"`, `"archaeological_site"`, and `"ARCHAEOLOGICAL_SITE"`) match accurately without mutating stored database text.

### 3.3 Missing Data, Weight Re-Normalization & Evidence Threshold

- Missing values are **never** treated as `0`.
- Two empty categorical sets are **never** counted as similarity (`comparable = false, score = null`).
- Competing approved population claims (differing counts or contexts in the latest year) mark `population` as non-comparable rather than silently selecting a canonical winner.
- **Conservative population comparison-context policy (aligned with ADR-005):** Both villages must carry a non-blank `comparisonContext`. Contexts are treated as compatible only when:
  1. Their stripped strings match verbatim, **or**
  2. Abstracting each village's own primary Arabic/English name (boundary-safe, length `>= 2`) yields identical templates with non-empty shared methodology text remaining — so differing locality names alone are never misinterpreted as differing demographic methodologies.
  When wording still differs (e.g., different measures, different languages, or village-specific census codes), `population` is marked `comparable = false, score = null` without asserting either semantic equivalence or methodological incompatibility.
- Let $C$ be the set of comparable dimensions for a candidate. Effective weights are re-normalized:

$$\tilde{w}_i = \frac{w_i}{\sum_{j \in C} w_j}, \qquad S(T, X) = \sum_{i \in C} \tilde{w}_i \cdot s_i(T, X)$$

- **Minimum evidence threshold:** A candidate is eligible only when $|C| \ge 2$ **and** `evidenceCoverage` $= \sum_{j \in C} w_j \ge 0.25$. Candidates failing this threshold are excluded and counted in `excludedForInsufficientEvidence`. Candidates with `similarityScore == 0.0` are not recommended as similar villages.

### 3.4 Deterministic Sorting & Tie-Breaking

Eligible recommendations are sorted strictly by:
1. `similarityScore` descending
2. `evidenceCoverage` descending
3. `distanceKm` ascending (`null` last)
4. `villageId` ascending

The target village itself and the synthetic demonstration village (`PublicVillageVisibility`) are never recommended.

### 3.5 Algorithm Complexity

Let $V$ be the number of visible villages, $E$ the total approved evidence rows across the 5 content tables, and $F$ the maximum distinct category tokens per village (typically $< 20$):
- **Database query:** Single pass aggregation across indexed visibility subsets: $O(V + E)$.
- **In-memory scoring:** $O(V \cdot F)$ (7 strategy evaluations per candidate; set intersection/union over small sorted sets).
- **Sorting:** $O(V \log V)$ deterministic sort, sliced to `limit` ($\le 20$).
- **Space complexity:** $O(V \cdot F)$.

## 4. REST API Contract

### Endpoint

`GET /api/v1/villages/{villageId}/recommendations?limit=5`

- **Authorization:** Public (`permitAll()` for `GET` only; unsafe methods such as `POST`/`PUT`/`DELETE` are denied by default).
- **Parameters:**
  - `villageId` (path, required): positive integer (`>= 1`).
  - `limit` (query, optional, default `5`): integer between `1` and `20`.

### Example Response (`200 OK`)

```json
{
  "targetVillageId": 1,
  "targetNameAr": "بتير",
  "targetNameEn": "Battir",
  "limit": 5,
  "minimumComparableDimensions": 2,
  "minimumEvidenceCoverage": 0.25,
  "evaluatedCandidates": 19,
  "excludedForInsufficientEvidence": 3,
  "disclaimer": "Similarity scores reflect weighted overlap across currently approved village evidence and are not probabilities or guarantees of factual accuracy.",
  "recommendations": [
    {
      "villageId": 3,
      "governorateId": 1,
      "governorateNameAr": "بيت لحم",
      "governorateNameEn": "Bethlehem",
      "nameAr": "حوسان",
      "nameEn": "Husan",
      "similarityScore": 0.9412,
      "distanceKm": 1.25,
      "comparableDimensions": 4,
      "totalDimensions": 7,
      "evidenceCoverage": 0.70,
      "sharedCharacteristics": [
        { "dimension": "economicActivities", "values": ["agriculture"] },
        { "dimension": "culturalHeritage", "values": ["archaeological_site"] }
      ],
      "dimensionScores": [
        {
          "dimension": "geographicDistance",
          "comparable": true,
          "score": 0.9512,
          "baseWeight": 0.25,
          "effectiveWeight": 0.3571,
          "explanation": "Located 1.25 km apart (very close geographic proximity)."
        }
      ],
      "explanations": [
        "Located 1.25 km apart (very close geographic proximity).",
        "Shares 1 of 1 approved economic activity categories: agriculture.",
        "Located in the same governorate (Bethlehem)."
      ]
    }
  ]
}
```

### Error Handling

All errors follow RFC 9457 `application/problem+json`:
- `400 Bad Request`: non-positive `villageId`, `limit < 1` or `limit > 20`, or non-numeric query parameters.
- `404 Not Found`: unknown `villageId` or synthetic demonstration village.
- `403 Forbidden` / `401 Unauthorized`: unsafe HTTP methods (`POST`, `PUT`, `DELETE`).

## 5. Security, Data Integrity & Performance

- Only `workflow_managed = true AND verification_status = 'APPROVED'` records are read; pending, rejected, and legacy rows are excluded in SQL.
- Population records further exclude superseded claims (`NOT EXISTS` approved successor).
- No private notes, reviewer IDs, decision reasons, or restricted source URLs are ever queried or serialized.
- Zero N+1 queries (1 SQL round-trip per request).
- Response caching is intentionally omitted to avoid serving stale evidence across 6 independent write modules (see ADR-007).
- **Measured representative evaluation (`AnalyticsScalePerformanceTest`, 2026-12-06):** Against a disposable PostgreSQL 17.11 Testcontainers instance populated with 200 synthetic villages and 1,000 approved evidence rows across all five content modules (3 warm-up calls, 10 measured calls in a rolled-back transaction), `RecommendationService.recommend(targetId, 5)` averaged **25.44 ms** per call with strictly deterministic outputs. This is an in-process service-layer measurement on a single development machine, not a production capacity estimate. See `perf/analytics-read.js` for HTTP load testing with k6.

## 6. Testing Strategy

- **Unit tests** (`RecommendationScorerTest`, `GeoDistanceAndNormalizerTest`): identical characteristics (`1.0`), completely disjoint characteristics (`0.0`, excluded from recommendations), missing coordinates, empty sets never treated as similar, insufficient evidence threshold, competing/distant-year/incompatible-context population exclusions, locality-name-templated context compatibility (Arabic and English), village-name-only context rejection, substring boundary safety, deterministic tie-breaking, and no self-recommendation.
- **PostgreSQL Testcontainers integration tests** (`RecommendationIntegrationTest`): end-to-end SQL CTE execution, exclusion of pending/rejected/legacy evidence, superseded population revision handling, competing claims handling, synthetic demo village exclusion (`404` as target, omitted as candidate), parameter validation (`400`), unknown ID (`404`), and authorization checks.
- **Scale check** (`AnalyticsScalePerformanceTest`) & k6 script (`perf/analytics-read.js`).

## 7. Limitations

- Similarity scores are **not** probabilities, causal relationships, or guarantees of factual equivalence.
- Recommendations reflect only currently approved evidence; villages with substantial unreviewed (`PENDING`) evidence may be excluded for insufficient comparable evidence until independently approved.
- Free-text descriptions are not semantically embedded; categorical matching relies on structured `*_type` fields.
