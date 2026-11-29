# Qaryati — Performance testing report

**Status:** Complete for the 2026-11-26 run: baseline, bottleneck, one optimization
(V8 trigram-indexed suggest) and after-change results. All numbers come from real k6 runs
on the environment in section 1; nothing is estimated.

Scripts, data preparation and run commands: [perf/README.md](../perf/README.md).

## 1. Environment

| Item | Value |
| --- | --- |
| Date of run | 2026-11-26 |
| Git commit (`git rev-parse --short HEAD`) | Baseline: `eeb6e0f`; after change: `405fcb9` |
| Machine (CPU, cores, RAM, OS) | Intel Core i7-11370H (4 cores / 8 threads), 19.8 GB RAM, Windows 11 Pro |
| Docker Desktop resources (CPUs / memory) | 8 CPUs / 9.6 GiB (Docker Engine 29.9.3) |
| Java / Spring Boot / PostgreSQL | 21.0.13 / 4.1.1 / 17.12 |
| How the app ran (Compose or `spring-boot:run`) | `docker compose up -d --build` (app + postgres containers) |
| Profile and relevant settings (cache, rate limits, pool size) | `dev`, `QARYATI_CACHE_TYPE=caffeine` (default), `QARYATI_RATE_LIMIT_WRITE_CAPACITY=100000`, `QARYATI_RATE_LIMIT_LOGIN_CAPACITY=1000`, Hikari default pool (10) |
| Seed data | 2000 villages (`SEED-Village-*`), 666 alternative names, 16 governorates, 1 source; write runs add pending population/history rows (595 of each after the baseline) |
| k6 version | v2.4.0 (windows/amd64), run on the same machine as the containers |

Run k6 on the same machine as the application only if that is documented here;
it competes for CPU and skews latency.

## 2. Scenarios

| Scenario | Script | Load profile | Endpoints |
| --- | --- | --- | --- |
| Read-heavy | `perf/read-heavy.js` | ramping VUs to `VUS` (default 20), `DURATION` steady, think time 1 s | `/villages/search`, `/villages/suggest`, `/villages?page=`, `/villages/{id}` |
| Write-oriented | `perf/write-oriented.js` | constant `VUS` (default 5), think time 1 s, one login per VU | `POST /population-records`, `POST /history-entries` |

## 3. Results

Copy values from the k6 end-of-test summary (or `--summary-export` JSON).
Throughput = `http_reqs` rate. Error rate = `http_req_failed` rate.

The k6 summary only breaks out endpoints that have a threshold, so per-endpoint
avg/p95 values were computed from the raw `--out csv=perf/results/<run>.csv` samples
of the same run (they match the summary where both exist, e.g. search p95 14.61 vs
14.62 ms). A first write-oriented run was discarded: k6 resets each VU's cookie jar
every iteration, so all writes after the first iteration failed CSRF with 403 (fixed
in `eeb6e0f` with `noCookiesReset: true`) and that run measured nothing useful.

### 3.1 Read-heavy

| Metric | Baseline | After change |
| --- | --- | --- |
| VUs / duration | 20 VUs, 30 s ramp + 2 m steady + 15 s ramp-down | same |
| Throughput (req/s) | 100.3 | 100.3 |
| Error rate | 0.00 % (0 / 16649) | 0.00 % (0 / 16649) |
| Search avg / p95 (ms) | 7.72 / 14.62 | 11.27 / 18.01 (unchanged code; see 3.3) |
| Suggest avg / p95 (ms) | 11.26 / 19.26 | **4.55 / 8.42** |
| Collection avg / p95 (ms) | 3.54 / 5.00 | 4.76 / 8.59 (unchanged code; see 3.3) |
| Details avg / p95 (ms) | 1.36 / 2.16 | 1.91 / 3.35 (unchanged code; see 3.3) |
| All requests avg / p95 (ms) | 4.43 / 12.99 | 4.38 / 13.39 |
| Thresholds passed? | Yes | Yes |

### 3.2 Write-oriented

| Metric | Baseline | After change |
| --- | --- | --- |
| VUs / duration | 5 VUs constant, 2 m | same |
| Throughput (req/s) | 9.89 | 9.74 |
| Error rate (and status codes seen) | 0.00 % (1180 × 201, 20 × 200 for CSRF/login) | 0.00 % (1160 × 201, 20 × 200 for CSRF/login) |
| Population create avg / p95 (ms) | 12.19 / 18.84 | 17.61 / 23.86 (unchanged code; see 3.3) |
| History create avg / p95 (ms) | 9.39 / 15.98 | 12.68 / 23.19 (unchanged code; see 3.3) |
| All requests avg / p95 (ms) | 12.23 / 18.08 | 17.61 / 24.63 |
| Thresholds passed? | Yes | Yes |

### 3.3 Same-conditions check (old vs new code, back to back)

Every endpoint, including those the change does not touch, was 30–45 % slower in the
"after" runs than in the morning baseline, and a second "after" read run reproduced it
(search 11.85 / 19.72 ms, suggest 4.85 / 9.13 ms). To separate host drift from a
regression, the pre-change code (`7fb4e8f`) was rebuilt and run against the **same**
database right after the "after" runs (V8 indexes present; the old query cannot use
them, see 4.2). Same scenarios, same settings, same warm-up run first.

| Endpoint avg / p95 (ms) | Old code, same conditions | New code (after change) |
| --- | --- | --- |
| Suggest | 16.59 / 32.25 | **4.55 / 8.42** |
| Search | 11.73 / 19.51 | 11.27 / 18.01 |
| Collection | 4.71 / 7.53 | 4.76 / 8.59 |
| Details | 1.82 / 2.88 | 1.91 / 3.35 |
| Read throughput (req/s) / errors | 99.2 / 0 % | 100.3 / 0 % |
| Population create | 18.10 / 27.96 | 17.61 / 23.86 |
| History create | 12.91 / 25.93 | 12.68 / 23.19 |
| Write throughput (req/s) / errors | 9.74 / 0 % | 9.74 / 0 % |

The untouched endpoints match within run-to-run noise, so their slowdown versus the
baseline column is environmental (k6 and both containers share one laptop), not caused
by the change. Suggest is the only endpoint that moved.

## 4. Bottleneck analysis

### 4.1 Evidence

- **Slowest endpoint:** `GET /villages/suggest`, avg 11.26 ms / p95 19.26 ms in the
  read-heavy baseline. It is slower than search (7.72 / 14.62 ms) even though it
  returns at most 10 rows and has no count query. Writes (p95 ≤ 18.84 ms) are well
  inside their 800 ms target and show no bottleneck at 5 VUs.
- **Slowest logged requests** (`com.qaryati.access`, by `X-Request-Id`): apart from a
  single 249 ms search that was the first request after container start (JIT and pool
  warm-up, request `40edc34d-…`), the five slowest reads were all suggest calls
  (39–54 ms, e.g. `dacec41e-6838-4e4c-a7c0-efdd4e46e067`).
- **Resources** (`docker stats`, sampled every 5 s during a 1-minute read-heavy run at
  20 VUs on the baseline code): `qaryati-db` 29–61 % CPU, `qaryati-app` 18–24 % CPU,
  app memory steady at ~546 MiB, database ~69 MiB. The database is the busier side.
  Hikari saturation and GC were not instrumented (no metrics endpoint exposed in `dev`).
- **Query plan** of the native `suggestByAnyName` query, parameters as sent by k6
  (`q=SEED-Alt-05`, limit 10), on the seeded data set:

  ```text
  Limit (actual time=7.295..7.298 rows=10 loops=1)
    Buffers: shared hit=4727
    ->  Sort  Sort Key: (name_ar ~~* 'SEED-Alt-05%') DESC, v.name_ar, v.id   (top-N heapsort)
          ->  Nested Loop (actual time=1.814..7.211 rows=33 loops=1)
                ->  Seq Scan on villages v (actual rows=2000 loops=1)  Buffers: shared hit=50
                ->  Limit (actual rows=0 loops=2000)                    Buffers: shared hit=4666
                      ->  Sort  Sort Key: (name ~~* 'SEED-Alt-05%') DESC, alternative, name
                            ->  Append (loops=2000)
                                  ->  Result  One-Time Filter: (v.name_ar ~~* '%SEED-Alt-05%')
                                  ->  Result  One-Time Filter: (v.name_en IS NOT NULL AND v.name_en ~~* '%SEED-Alt-05%')
                                  ->  Index Only Scan using idx_village_names_village_id_name on village_names n
                                        Index Cond: (village_id = v.id)
                                        Filter: (name ~~* '%SEED-Alt-05%')   Heap Fetches: 666
  Planning Time: 0.784 ms
  Execution Time: 7.373 ms
  ```

### 4.2 Root cause

The query is driven from `villages`: it reads **every** village (2000) and, per
village, runs the `LATERAL` subquery: two `ILIKE '%term%'` checks on the primary names
plus an index probe into `village_names` — 2000 loops and 4727 buffer hits to return
33 matching villages. Cost therefore grows linearly with the number of villages,
not with the number of matches.

Two facts make indexes useless for it as written:

1. `ILIKE '%term%'` has a leading wildcard, which the existing B-tree indexes on
   `name_ar`, `name_en` and `(village_id, name)` cannot serve.
2. Even with trigram indexes (checked inside a rolled-back transaction: `pg_trgm` +
   GIN `gin_trgm_ops` on all three name columns), the plan is **unchanged** — still a
   seq scan of `villages` with 2000 LATERAL loops and 4721 buffers — because the
   match filter lives inside the per-row LATERAL subquery, so the planner has no
   predicate on `villages` it could push into an index scan.

`/villages/search` has the same leading-wildcard pattern (Criteria API
`lower(col) LIKE '%term%' OR EXISTS (…)`) and is the next candidate; it was left
unchanged so that only one change is measured.

## 5. Improvement (before/after)

| Item | Value |
| --- | --- |
| Change made | Trigram-indexed name suggest, commit `405fcb9`: Flyway `V8__village_name_trigram_indexes.sql` (`pg_trgm` + GIN `gin_trgm_ops` on `villages.name_ar`, `villages.name_en`, `village_names.name`) and `VillageRepository.suggestByAnyName` rewritten to select matching names first, then `DISTINCT ON (village_id)` for the best match per village. Response contents and ranking unchanged (identical rows to the old query for 8 probe terms incl. Arabic and no-match; repository tests extended, 365 tests pass). |
| Hypothesis and evidence that motivated it | Suggest was the slowest endpoint (p95 19.26 ms) and its plan scanned all 2000 villages with 2000 LATERAL loops (4727 buffers) to find 33 matches; trigram indexes alone were not used by that query shape (section 4). |
| Metric compared | `GET /villages/suggest` avg / p95 in the read-heavy scenario (20 VUs, 2 m), plus `EXPLAIN (ANALYZE, BUFFERS)` of the query |
| Before → after (k6, vs morning baseline) | avg 11.26 → **4.55 ms** (−60 %), p95 19.26 → **8.42 ms** (−56 %) |
| Before → after (k6, same conditions, 3.3) | avg 16.59 → **4.55 ms** (3.6× faster), p95 32.25 → **8.42 ms** (3.8× faster) |
| Before → after (query plan) | 7.37 → 4.67 ms execution; shared buffers 4727 → 168; 2000 LATERAL loops → one pass per name column |
| Side effects | Throughput unchanged (~100 req/s read, ~9.7 req/s write; both are fixed by think time, not server capacity). Error rate 0 % before and after. Other endpoints and writes unchanged under the same conditions (3.3). V8 index build took 59 ms on this data set. |
| Conclusion | The change removes the per-village work, which was the measured bottleneck: suggest went from the slowest read endpoint to the second fastest. All thresholds pass before and after. |

### 5.1 Caveats and next steps

- **At 2000 villages the planner does not use the new GIN indexes yet.** It picks
  sequential scans for each name column (the tables are 50 pages); the gain above comes
  from the query rewrite. With `enable_seqscan = off` the same query uses
  `idx_villages_name_ar_trgm`/`idx_villages_name_en_trgm` and runs in 0.65–0.73 ms
  instead of 4.4 ms, so the indexes are expected to take over as the tables grow. That
  is an expectation, not yet measured at a larger `QARYATI_SEED_VILLAGE_COUNT`.
- The host became ~40 % slower between the baseline and the after runs (section 3.3).
  Compare runs only within the same session, ideally back to back as in 3.3, and
  preferably with k6 on a separate machine.
- `/villages/search` (now the slowest read at p95 ≈ 18–20 ms) still uses
  `lower(col) LIKE '%term%' OR EXISTS (…)` and gets no index help; it is the next
  candidate, measured separately.
- The report records raw exports under `perf/results/` (Git-ignored), named
  `baseline-*`, `after-*`, `recheck-baseline-*`. They were unavailable during the
  documentation review; these recorded results were not independently reproduced
  or re-derived. Retain CSV samples, summary JSON, logs, settings, versions and
  commit IDs outside Git so teammates can audit the reported comparisons.

## 6. Cleaning up synthetic data

Seed rows are tagged `SEED-`. Write runs create pending records and audit entries that
the API cannot delete. Prefer a disposable database for load tests. If the team agrees
to remove seed data from a development database, take a backup first; deleting rows
directly bypasses the audit trail and is a deliberate, manual decision.
