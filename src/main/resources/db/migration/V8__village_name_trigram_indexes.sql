-- Trigram indexes for substring name lookups (GET /api/v1/villages/suggest).
--
-- The suggest query matches with ILIKE '%term%'. A leading wildcard cannot use the
-- B-tree indexes from V1; pg_trgm GIN indexes (gin_trgm_ops) support LIKE and ILIKE
-- with arbitrary wildcards. Patterns shorter than three characters yield no trigrams
-- and fall back to a full index or sequential scan, with identical results.
-- Baseline measurements and plans: docs/performance.md.
--
-- pg_trgm is a trusted extension (PostgreSQL 13+), so the database owner can create it.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX idx_villages_name_ar_trgm ON villages USING gin (name_ar gin_trgm_ops);
CREATE INDEX idx_villages_name_en_trgm ON villages USING gin (name_en gin_trgm_ops);
CREATE INDEX idx_village_names_name_trgm ON village_names USING gin (name gin_trgm_ops);
