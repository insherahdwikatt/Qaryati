
# Qaryati — Database Design

**Project:** Qaryati — Palestinian Villages Knowledge Platform  
**Status:** Initial design draft for team review  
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

This document proposes the relational database design for Qaryati. The database must support structured village information, historical population records, geography, heritage, agriculture, public facilities, data sources, user permissions, and audit history.

The design prioritizes data integrity, traceability, and maintainability. It is a draft: the team must approve the final entities, constraints, and workflows before implementation.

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

## 5. Proposed ERD

The following diagram shows the main relationships. It is a conceptual draft, not the final SQL schema.

```mermaid
erDiagram
    GOVERNORATES ||--o{ VILLAGES : contains
    VILLAGES ||--o{ VILLAGE_NAMES : has
    VILLAGES ||--o{ POPULATION_RECORDS : has
    SOURCES ||--o{ POPULATION_RECORDS : supports
    VILLAGES ||--o{ HISTORY_ENTRIES : has
    SOURCES o|--o{ HISTORY_ENTRIES : supports
    VILLAGES ||--o{ HERITAGE_ITEMS : has
    SOURCES o|--o{ HERITAGE_ITEMS : supports
    VILLAGES ||--o{ ECONOMIC_ACTIVITIES : has
    VILLAGES ||--o{ FACILITIES : has
    VILLAGES ||--o{ VILLAGE_NEIGHBORS : village
    VILLAGES ||--o{ VILLAGE_NEIGHBORS : neighbor
    USERS ||--o{ POPULATION_RECORDS : creates
    USERS ||--o{ HISTORY_ENTRIES : creates
    USERS ||--o{ AUDIT_LOGS : performs
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : assigned
```

The complete ERD will be updated after the team approves the source-association model, verification workflow, and final table constraints.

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

**Performance note:** These are candidates, not proven optimizations. The team must inspect actual query plans and load-test results before claiming performance improvements. Text-search strategy and geographic distance queries require separate evaluation.

## 7. Transactions and data integrity

- Creating or updating a record and writing its required audit entry should succeed or fail together.
- Verification-status changes and their audit entries should be handled within an appropriate transaction.
- Foreign keys must prevent references to nonexistent villages, sources, and users.
- Deletion rules must preserve required historical and audit evidence.
- Application-level validation must complement database constraints.

**Open decision:** Whether protected records are soft-deleted, archived, or physically removed, and which roles may perform each operation.

## 8. External geographic integration

External API responses must not be treated as automatically verified village data.

The application will access the selected provider through a replaceable integration interface. The team must define how coordinates and provider metadata are reviewed, cached, and persisted.

**Open decision:** Whether to store provider-specific identifiers, response timestamps, and external lookup history in separate tables.

## 9. Native SQL candidates

Spring Data JPA / Hibernate will handle ordinary persistence operations. Selected native SQL queries may be used where they provide a clear benefit, such as:

- A documented search query across primary and alternative village names.
- A geographic proximity query if supported by the chosen database strategy.
- A reporting or aggregation query that is clearer or more efficient in SQL.

The team must choose actual native SQL examples during implementation and document why they were used.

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
