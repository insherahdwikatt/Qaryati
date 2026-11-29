
# Qaryati — Database Design

**Project:** Qaryati — Palestinian Villages Knowledge Platform
**Status:** Initial design draft for team review; section 5 shows the implemented schema (V1–V8) and section 9 the implemented native queries (updated 2026-11-26)
**Database:** PostgreSQL
**Persistence:** Spring Data JPA / Hibernate, with selected native SQL queries
**Migration tool:** Flyway
**Basis:** `docs/requirements.md` and `docs/use-cases.md`

## 1. Purpose

Implementation update (Phase 6): V1 sources/audit_logs remain unchanged. V2 adds
village_sources with a generated ID, unique (village_id, source_id), optional
citation_details, database linked_at and non-cascading village/source FKs.
See [sources/provenance/audit](sources-provenance-audit.md) and ADR-004 for the
implemented schema, type/action vocabulary and selected JSON change_summary.
The conceptual draft below is not rewritten as an instructor requirement.

Implementation update (Phase 7): [population.md](population.md) and ADR-005 describe
V3's actual review model. Population keeps V1 fields and non-cascading source/village
FKs; adds bounded comparison_context, record citation, reviewer/time/reason, version,
revision/supersedes_id, workflow_managed and legacy_verification_status. Legacy rows
retain original evidence/actors and old status snapshot but become private
LEGACY_UNREVIEWED, never automatically approved. Managed claims use a NULLS NOT DISTINCT
partial unique identity index including source/date/context/revision, plus one
successor per original. New workflow checks and reviewer/self-reference FKs preserve
attribution/evidence. See the implemented ERD in the population guide; the conceptual
draft below remains historical baseline, not a revised instructor specification.

This document records the implemented relational design and its historical conceptual baseline. The database must support structured village information, historical population records, geography, heritage, agriculture, public facilities, data sources, user permissions, and audit history.

The design prioritizes integrity, traceability and maintainability. Section 3 preserves the original conceptual proposal; section 5 and migrations are authoritative for the implemented schema. Proposed fields/policies below are not new instructor requirements.

## 2. Design principles

- Use PostgreSQL as the relational database.
- Use a stable primary key for each entity.
- Keep dated population records separate from the main village record.
- Preserve alternative village names instead of storing them in one text field.
- Associate population and applicable historical information with sources.
- Use foreign keys to enforce relationships.
- Use database constraints alongside application-level validation.
- Record important modifications in an audit log.
- Use Flyway migrations to manage schema changes.
- Define indexes based on actual API queries and performance measurements.

**Proposed convention:** Use `BIGINT` generated primary keys, `TIMESTAMPTZ` for timestamps, and `NUMERIC` for geographic coordinates. Exact SQL types will be finalized in the migration scripts.

## 3. Core tables

### 3.1 `governorates`

Stores administrative governorates.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `name_ar` | VARCHAR | Arabic name; required |
| `name_en` | VARCHAR | English name, if available |
| `created_at` | TIMESTAMPTZ | Creation timestamp |

**Relationship:** One governorate may contain many villages.

### 3.2 `villages`

Stores the main identity and location information for each village.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `governorate_id` | BIGINT | Foreign key to `governorates` |
| `name_ar` | VARCHAR | Primary Arabic name; required |
| `name_en` | VARCHAR | English name, if available |
| `name_origin` | TEXT | Documented origin or meaning of the name |
| `local_affiliation` | VARCHAR | Relevant municipal or local affiliation |
| `location_description` | TEXT | Structured or descriptive location information |
| `latitude` | NUMERIC | Nullable until reliable coordinates are available |
| `longitude` | NUMERIC | Nullable until reliable coordinates are available |
| `elevation_m` | NUMERIC | Optional elevation in meters |
| `land_area_km2` | NUMERIC | Optional land area in square kilometers |
| `created_at` | TIMESTAMPTZ | Creation timestamp |
| `updated_at` | TIMESTAMPTZ | Last modification timestamp |

**Proposed constraints:**
- `name_ar` must not be blank.
- `latitude`, when present, must be between -90 and 90.
- `longitude`, when present, must be between -180 and 180.
- `land_area_km2`, when present, must be positive.
- `governorate_id` must reference an existing governorate.

**Open decision:** Whether the governorate relationship is mandatory when a village is first submitted with incomplete information.

### 3.3 `village_names`

Stores alternative spellings, transliterations, former names, and historical names.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `village_id` | BIGINT | Foreign key to `villages` |
| `name` | VARCHAR | Alternative name; required |
| `language_code` | VARCHAR | Optional language code |
| `name_type` | VARCHAR | Proposed values: alternative, transliteration, former, historical |
| `notes` | TEXT | Optional explanation |

**Relationship:** One village may have many alternative names.

**Proposed constraint:** Prevent exact duplicate entries for the same village, name, and name type where appropriate.

### 3.4 `village_neighbors`

Represents documented geographic relationships between villages.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `village_id` | BIGINT | Foreign key to `villages` |
| `neighbor_village_id` | BIGINT | Foreign key to `villages` |
| `relationship_description` | TEXT | Optional description |

**Proposed constraints:**
- A village cannot be its own neighbor.
- Prevent duplicate relationships.
- Define whether neighboring relationships are stored once or in both directions.

**Open decision:** Nearby cities that are not modeled as villages may require a separate settlement or geographic-place entity.

### 3.5 `sources`

Stores references used to support village information.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `title` | VARCHAR | Source title; required |
| `source_type` | VARCHAR | Proposed values: book, report, website, archive, other |
| `author_or_organization` | VARCHAR | Optional author or organization |
| `url` | TEXT | Optional source URL |
| `publication_date` | DATE | Optional publication date |
| `citation_details` | TEXT | Page number, archive reference, or other citation details |
| `created_at` | TIMESTAMPTZ | Creation timestamp |

A source may support multiple records. A record may need multiple sources; the initial relationships below use one primary source per record, with the option to introduce association tables when the team finalizes the provenance policy.

### 3.6 `population_records`

Stores dated population figures. Population must not be represented as one permanent field on `villages`.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `village_id` | BIGINT | Foreign key to `villages` |
| `source_id` | BIGINT | Foreign key to `sources`; required |
| `population_value` | BIGINT | Population figure; required |
| `reference_year` | INTEGER | Reference year |
| `reference_date` | DATE | Optional more precise reference date |
| `notes` | TEXT | Context or methodology |
| `verification_status` | VARCHAR | Proposed review status |
| `created_by` | BIGINT | Foreign key to `users` |
| `created_at` | TIMESTAMPTZ | Creation timestamp |
| `updated_at` | TIMESTAMPTZ | Last modification timestamp |

**Proposed constraints:**
- Population must be zero or greater.
- A reference year or date must be supplied.
- A source is mandatory.
- The reference year must agree with the reference date when both are supplied.

**Important:** Do not make `(village_id, reference_year)` globally unique before the team decides how to preserve conflicting figures from different sources.

### 3.7 `history_entries`

Stores historical overviews and timeline entries.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `village_id` | BIGINT | Foreign key to `villages` |
| `source_id` | BIGINT | Foreign key to `sources`, where applicable |
| `entry_type` | VARCHAR | Proposed values: overview, event |
| `title` | VARCHAR | Optional heading |
| `description` | TEXT | Historical information; required |
| `event_date` | DATE | Optional exact event date |
| `event_year` | INTEGER | Optional year when exact date is unknown |
| `verification_status` | VARCHAR | Proposed review status |
| `created_by` | BIGINT | Foreign key to `users` |
| `created_at` | TIMESTAMPTZ | Creation timestamp |
| `updated_at` | TIMESTAMPTZ | Last modification timestamp |

**Design note:** Historical dates may be approximate or disputed. The final design must define how to represent uncertain dates without inventing precision.

### 3.8 `heritage_items`

Stores landmarks, heritage sites, and cultural characteristics.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `village_id` | BIGINT | Foreign key to `villages` |
| `source_id` | BIGINT | Optional foreign key to `sources` |
| `name` | VARCHAR | Item name; required |
| `item_type` | VARCHAR | Proposed category |
| `description` | TEXT | Description |
| `latitude` | NUMERIC | Optional coordinates |
| `longitude` | NUMERIC | Optional coordinates |
| `verification_status` | VARCHAR | Proposed review status |
| `created_at` | TIMESTAMPTZ | Creation timestamp |
| `updated_at` | TIMESTAMPTZ | Last modification timestamp |

Possible categories include archaeological sites, traditional buildings, springs, religious sites, viewpoints, crafts, foods, and cultural practices. The team must decide whether cultural characteristics should remain in this table or become a separate entity.

### 3.9 `economic_activities`

Stores agriculture and local economic information.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `village_id` | BIGINT | Foreign key to `villages` |
| `activity_type` | VARCHAR | Proposed values: crop, agricultural_product, craft, industry, other |
| `name` | VARCHAR | Activity or product name; required |
| `description` | TEXT | Optional details |

**Relationship:** One village may have many economic activities.

### 3.10 `facilities`

Stores selected public facilities as informational records.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `village_id` | BIGINT | Foreign key to `villages` |
| `name` | VARCHAR | Facility name; required |
| `facility_type` | VARCHAR | Proposed category |
| `description` | TEXT | Optional details |
| `latitude` | NUMERIC | Optional coordinates |
| `longitude` | NUMERIC | Optional coordinates |

Possible facility categories include schools, clinics, libraries, community centers, parks, and sports facilities.

**Scope note:** This table does not implement municipal complaints or facility-service management.

## 4. Users, permissions, and auditing

### 4.1 `users`

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `username` | VARCHAR | Unique; required |
| `email` | VARCHAR | Unique if email-based accounts are used |
| `password_hash` | VARCHAR | Secure password hash; never store plaintext passwords |
| `enabled` | BOOLEAN | Account status |
| `created_at` | TIMESTAMPTZ | Creation timestamp |

**Open decision:** The exact authentication mechanism and whether all accounts require email addresses.

### 4.2 `roles`

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `name` | VARCHAR | Unique role name |

Proposed roles for discussion: `CONTRIBUTOR`, `VERIFIER`, and `ADMINISTRATOR`. A visitor may access public endpoints without a database account.

### 4.3 `user_roles`

| Column | Proposed type | Notes |
| --- | --- | --- |
| `user_id` | BIGINT | Foreign key to `users` |
| `role_id` | BIGINT | Foreign key to `roles` |

**Primary key:** `(user_id, role_id)`.

This table supports multiple roles per user if the team approves that model.

### 4.4 `audit_logs`

Stores important changes to protected information.

| Column | Proposed type | Notes |
| --- | --- | --- |
| `id` | BIGINT | Primary key |
| `actor_user_id` | BIGINT | Foreign key to `users`, where available |
| `entity_type` | VARCHAR | Type of changed entity |
| `entity_id` | BIGINT | Identifier of changed record |
| `action` | VARCHAR | Proposed values: create, update, verify, reject, remove, permission_change |
| `change_summary` | TEXT | Description of the change |
| `occurred_at` | TIMESTAMPTZ | Change timestamp |

**Design note:** `entity_type` and `entity_id` form a generic audit reference rather than a conventional foreign key. The team must define how much before/after information is retained and ensure sensitive values are not logged.

## 5. Implemented ERD (Flyway V1–V8)

The diagram reflects the schema after migrations V1–V8 as implemented, replacing the
earlier conceptual draft. Workflow columns are abbreviated as *review* = `version`,
`workflow_managed`, `verification_status`, `reviewed_by`, `reviewed_at`,
`decision_reason`. All foreign keys are non-cascading; deleting a referenced village,
source or user is rejected while dependants exist.

| Version | Change |
| --- | --- |
| V1 | Core tables, users/roles, audit_logs and initial indexes |
| V2 | `village_sources` association (village-level provenance) |
| V3 | Population review: review columns, comparison context, citation, revisions (`supersedes_id`), legacy quarantine |
| V4 | History review columns, constraints and visibility index |
| V5 | Heritage `created_by` plus review columns |
| V6 | Economic activity `source_id`, `created_by`, timestamps plus review columns |
| V7 | Facility `source_id`, `created_by`, timestamps plus review columns |
| V8 | `pg_trgm` extension and GIN trigram indexes on `villages.name_ar`, `villages.name_en`, `village_names.name` (substring name suggest; see [performance.md](performance.md)) |

```mermaid
erDiagram
    GOVERNORATES ||--o{ VILLAGES : "contains (optional)"
    VILLAGES ||--o{ VILLAGE_NAMES : "alternative names"
    VILLAGES ||--o{ VILLAGE_NEIGHBORS : "village_id"
    VILLAGES ||--o{ VILLAGE_NEIGHBORS : "neighbor_village_id"
    VILLAGES ||--o{ VILLAGE_SOURCES : cites
    SOURCES ||--o{ VILLAGE_SOURCES : "cited by"
    VILLAGES ||--o{ POPULATION_RECORDS : has
    SOURCES ||--o{ POPULATION_RECORDS : supports
    POPULATION_RECORDS |o--o| POPULATION_RECORDS : "supersedes (correction)"
    VILLAGES ||--o{ HISTORY_ENTRIES : has
    SOURCES |o--o{ HISTORY_ENTRIES : supports
    VILLAGES ||--o{ HERITAGE_ITEMS : has
    SOURCES |o--o{ HERITAGE_ITEMS : supports
    VILLAGES ||--o{ ECONOMIC_ACTIVITIES : has
    SOURCES |o--o{ ECONOMIC_ACTIVITIES : supports
    VILLAGES ||--o{ FACILITIES : has
    SOURCES |o--o{ FACILITIES : supports
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : "assigned in"
    USERS |o--o{ POPULATION_RECORDS : "created_by / reviewed_by"
    USERS |o--o{ HISTORY_ENTRIES : "created_by / reviewed_by"
    USERS |o--o{ HERITAGE_ITEMS : "created_by / reviewed_by"
    USERS |o--o{ ECONOMIC_ACTIVITIES : "created_by / reviewed_by"
    USERS |o--o{ FACILITIES : "created_by / reviewed_by"
    USERS |o--o{ AUDIT_LOGS : "actor_user_id"

    GOVERNORATES {
        bigint id PK
        varchar name_ar "NOT NULL, nonblank"
        varchar name_en
        timestamptz created_at
    }
    VILLAGES {
        bigint id PK
        bigint governorate_id FK "nullable"
        varchar name_ar "NOT NULL, nonblank"
        varchar name_en
        text name_origin
        varchar local_affiliation
        text location_description
        numeric latitude "-90..90"
        numeric longitude "-180..180"
        numeric elevation_m
        numeric land_area_km2 "> 0"
        timestamptz created_at
        timestamptz updated_at
    }
    VILLAGE_NAMES {
        bigint id PK
        bigint village_id FK
        varchar name "UNIQUE(village_id, name, name_type)"
        varchar language_code
        varchar name_type
        text notes
    }
    VILLAGE_NEIGHBORS {
        bigint id PK
        bigint village_id FK
        bigint neighbor_village_id FK "<> village_id"
        text relationship_description
    }
    SOURCES {
        bigint id PK
        varchar title "NOT NULL"
        varchar source_type
        varchar author_or_organization
        text url
        date publication_date
        text citation_details
        timestamptz created_at
    }
    VILLAGE_SOURCES {
        bigint id PK
        bigint village_id FK "UNIQUE(village_id, source_id)"
        bigint source_id FK
        text citation_details
        timestamptz linked_at
    }
    POPULATION_RECORDS {
        bigint id PK
        bigint village_id FK
        bigint source_id FK "NOT NULL"
        bigint population_value ">= 0"
        int reference_year
        date reference_date
        varchar comparison_context "V3"
        text citation_details "V3"
        bigint supersedes_id FK "V3, UNIQUE"
        int revision "V3"
        varchar legacy_verification_status "V3"
        bigint created_by FK
        string review "V3 workflow columns"
    }
    HISTORY_ENTRIES {
        bigint id PK
        bigint village_id FK
        bigint source_id FK
        varchar entry_type
        varchar title
        text description "NOT NULL"
        date event_date
        int event_year
        bigint created_by FK
        string review "V4 workflow columns"
    }
    HERITAGE_ITEMS {
        bigint id PK
        bigint village_id FK
        bigint source_id FK
        varchar name "NOT NULL"
        varchar item_type
        text description
        numeric latitude
        numeric longitude
        bigint created_by FK "V5"
        string review "V5 workflow columns"
    }
    ECONOMIC_ACTIVITIES {
        bigint id PK
        bigint village_id FK
        bigint source_id FK "V6"
        varchar activity_type
        varchar name "NOT NULL"
        text description
        bigint created_by FK "V6"
        string review "V6 workflow columns"
    }
    FACILITIES {
        bigint id PK
        bigint village_id FK
        bigint source_id FK "V7"
        varchar name "NOT NULL"
        varchar facility_type
        text description
        numeric latitude
        numeric longitude
        bigint created_by FK "V7"
        string review "V7 workflow columns"
    }
    USERS {
        bigint id PK
        varchar username "UNIQUE"
        varchar email "UNIQUE"
        varchar password_hash "BCrypt"
        boolean enabled
        timestamptz created_at
    }
    ROLES {
        bigint id PK
        varchar name "UNIQUE"
    }
    USER_ROLES {
        bigint user_id PK, FK
        bigint role_id PK, FK
    }
    AUDIT_LOGS {
        bigint id PK
        bigint actor_user_id FK
        varchar entity_type "generic target, no FK"
        bigint entity_id
        varchar action
        text change_summary "JSON"
        timestamptz occurred_at
    }
```

Geocoded coordinates (ADR-006) need no schema change: the provider and place ID of
applied coordinates are recorded in the village's `UPDATE` audit entry
(`coordinateSource`); no migration was needed for it. V8 only adds indexes.

## 6. Proposed indexes

Initial index candidates based on the documented use cases:

| Table | Candidate index | Reason |
| --- | --- | --- |
| `villages` | `governorate_id` | Filter villages by governorate |
| `villages` | `name_ar`, `name_en` | Village search |
| `village_names` | `village_id`, `name` | Search alternative names |
| `population_records` | `village_id`, `reference_year` | Retrieve population history |
| `history_entries` | `village_id`, `event_year` | Retrieve village timeline |
| `heritage_items` | `village_id`, `item_type` | Filter village heritage |
| `audit_logs` | `entity_type`, `entity_id`, `occurred_at` | Retrieve audit history |

**Performance note:** This historical candidate list is not a list of measured gains. V8 and the suggest query rewrite have recorded plans and k6 comparisons in [performance.md](performance.md); the small fixture did not select the GIN indexes. Raw exports were unavailable for independent reanalysis here. Larger-scale index selection, search optimization and distance queries require separate evaluation.

## 7. Transactions and data integrity

- Implemented service writes and their required audit entries succeed or fail in the same transaction.
- Review transitions and audit records share the service transaction.
- Foreign keys must prevent references to nonexistent villages, sources, and users.
- Deletion rules must preserve required historical and audit evidence.
- Application-level validation must complement database constraints.

**Current policy:** Village/source deletion is physical, administrator-only and blocked by dependent foreign keys. Reviewed content has no delete endpoint; population corrections preserve lineage. There is no general soft-delete/archive API.

## 8. External geographic integration

External API responses must not be treated as automatically verified village data.

The application accesses Nominatim through a replaceable port/adapter. Administrators choose suggestions explicitly; success caching, pacing, bounded retries and timeout handling are implemented.

**Current policy:** No separate lookup-history table is implemented; applied provider/place provenance is in the audit entry.

**Implemented (2026-11-26, [ADR-006](adr/ADR-006-external-geocoding.md)):** no new tables.
Suggestions are cached in memory only. When an administrator applies one, only
`villages.latitude/longitude` change, and the provider and place ID (for example
`nominatim:12345`) are recorded as `coordinateSource` in the same-transaction `UPDATE`
audit entry together with the before/after coordinates and the acting user.

## 9. Native SQL queries

Spring Data JPA / Hibernate handles ordinary persistence operations. Two application
queries use `@Query(nativeQuery = true)` because PostgreSQL features make them clearer
than JPQL/Criteria. Both use bound parameters only and are covered by repository tests
on disposable PostgreSQL (`VillageNativeSearchRepositoryTest`,
`PopulationSummaryRepositoryTest`).

| Query | Endpoint | Why native |
| --- | --- | --- |
| `VillageRepository.suggestByAnyName` | `GET /api/v1/villages/suggest` | `ILIKE … ESCAPE` over `name_ar`, `name_en` and `village_names.name`, matching names first (one `ILIKE` per column, servable by the V8 trigram indexes), then `DISTINCT ON (village_id)` keeps one best match per village (prefix before substring, primary before alternative names). JPQL has no `DISTINCT ON`, so the equivalent would need duplicates removed in memory. |
| `PopulationRepository.summarizeByGovernorate` | `GET /api/v1/population-summaries/governorates` | CTEs, a `RANK()` window per village, `COUNT(*) FILTER (…)` and grouped aggregates in one round trip. Counts only managed `APPROVED` claims without an approved successor and reports competing claims as a low/high range (ADR-005: no winner is chosen). |

User text is matched literally: `%`, `_` and `\` are escaped before binding. The `%term%`
patterns cannot use the B-tree name indexes; V8 adds `pg_trgm` GIN indexes for the suggest
query, motivated and measured in [performance.md](performance.md). `/villages/search` (Criteria API) is not yet index-assisted.
Earlier candidates not implemented: a geographic proximity query (no PostGIS; would
need its own evaluation).

## 10. Decisions required before Flyway migrations

1. Finalize required and optional village fields.
2. Confirm the role and permission model.
3. Define verification statuses and allowed transitions.
4. Decide how multiple sources and conflicting values are represented.
5. Define deletion and audit-retention rules.
6. Finalize historical and approximate date representation.
7. Decide whether cultural characteristics require a separate table.
8. Confirm the geographic data types and proximity-query approach.
9. Review the final ERD and database constraints with the team.

No Flyway migration should be treated as final until these decisions are reviewed.
