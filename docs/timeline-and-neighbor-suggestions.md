# Optional Enhancements: Historical Timeline, Geographic Neighbor Suggestions & Search Evaluation

## 1. Historical Village Timeline (`com.qaryati.timeline`)

### Purpose & Integrity Rules
Combines explicitly dated approved `history_entries` and effective (non-superseded) approved `population_records` into a single chronological sequence (`GET /api/v1/villages/{villageId}/timeline`, public).

Strict data-integrity rules:
- **No fabricated dates:** Undated approved history entries (`event_date IS NULL AND event_year IS NULL`) are excluded from the dated sequence and transparently counted in `undatedApprovedHistoryCount`.
- **Explicit date precision:** Every item declares `datePrecision` as either `EXACT_DATE` or `YEAR_ONLY`.
- **Provenance & review visibility:** Only workflow-managed `APPROVED` records appear, with minimal public source references (`id`, `title`, `sourceType`, `publicationDate`) and no private notes or source URLs.
- **Deterministic sorting:** `year ASC`, `exactDate ASC NULLS FIRST`, `recordType ASC`, `recordId ASC`.

### Frontend
Exposed as the **"الخط الزمني"** tab inside the village details view (`VillageTimeline.jsx`).

---

## 2. Geographic Neighbor Suggestions (`com.qaryati.village`)

### Purpose & Integrity Rules
Computes nearest visible villages using the Haversine formula (`GET /api/v1/villages/{villageId}/neighbors/suggestions?limit=5&maxDistanceKm=25`, public; `limit` `1..20`, `maxDistanceKm` `0.1..500.0`).

Strict separation from documented relationships:
- Strictly **read-only**: never creates, updates, or deletes rows in `village_neighbors`.
- Cross-checks existing directed rows in `village_neighbors` and labels every item explicitly:
  - `alreadyDocumentedNeighbor: true`, `classification: "DOCUMENTED_NEIGHBOR"`
  - `alreadyDocumentedNeighbor: false`, `classification: "GEOGRAPHIC_SUGGESTION"`
- When target village coordinates are missing, returns `hasTargetCoordinates: false` and an empty `suggestions` list rather than fabricating locations.
- Excludes self and the synthetic demonstration village (`PublicVillageVisibility`).

### Frontend
Displayed inside the **"القرى المجاورة"** tab below officially documented neighbors (`NeighborSuggestions.jsx`), with distinct visual badges and a clear disclaimer.

---

## 3. Architectural Evaluation: Advanced Arabic Search (Deferred by Design)

We evaluated adding Arabic text normalization (`أ/إ/آ -> ا`, `ة -> ه`, `ى -> ي`, stripping diacritics/tashkeel) and typo tolerance across village search:

- **Existing contract constraint:** `GET /api/v1/villages/search` and `GET /api/v1/villages/suggest` have strict existing test contracts (literal case-folded matching without Arabic normalization) and documented `V8` `pg_trgm` GIN indexes (`idx_villages_name_ar_trgm`, `idx_villages_name_en_trgm`, `idx_village_names_name_trgm`) with measured k6 baselines in `docs/performance.md`.
- **Index & migration trade-off:** Applying SQL `TRANSLATE`/`REGEXP_REPLACE` directly on indexed columns inside a query prevents PostgreSQL from using the `V8` GIN trigram indexes unless a new Flyway migration (`V9`) defines an `IMMUTABLE` normalization function and functional GIN indexes.
- **Decision:** Rather than introducing a premature schema migration (`V9`) or bypassing existing trigram indexes, we preserved the existing search and suggest contracts untouched and documented this clear evolution path:
  1. Add a Flyway migration creating an `IMMUTABLE` Arabic normalization helper and functional `gin_trgm_ops` indexes on normalized `name_ar` and `village_names.name`.
  2. Expose an additive endpoint (e.g., `GET /api/v1/villages/search/arabic`) using PostgreSQL `pg_trgm` `similarity()` / `word_similarity()` ranking while keeping `/search` and `/suggest` 100% backward-compatible.
