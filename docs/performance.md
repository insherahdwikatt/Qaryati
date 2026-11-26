# Qaryati — Performance testing report

**Status:** Baseline recorded 2026-11-26. All numbers below come from real k6 runs
on the environment in section 1; nothing is estimated.

Scripts, data preparation and run commands: [perf/README.md](../perf/README.md).

## 1. Environment

| Item | Value |
| --- | --- |
| Date of run | 2026-11-26 |
| Git commit (`git rev-parse --short HEAD`) | Baseline: `eeb6e0f` |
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
| VUs / duration | 20 VUs, 30 s ramp + 2 m steady + 15 s ramp-down | TBD |
| Throughput (req/s) | 100.3 | TBD |
| Error rate | 0.00 % (0 / 16649) | TBD |
| Search avg / p95 (ms) | 7.72 / 14.62 | TBD |
| Suggest avg / p95 (ms) | 11.26 / 19.26 | TBD |
| Collection avg / p95 (ms) | 3.54 / 5.00 | TBD |
| Details avg / p95 (ms) | 1.36 / 2.16 | TBD |
| All requests avg / p95 (ms) | 4.43 / 12.99 | TBD |
| Thresholds passed? | Yes | TBD |

### 3.2 Write-oriented

| Metric | Baseline | After change |
| --- | --- | --- |
| VUs / duration | 5 VUs constant, 2 m | TBD |
| Throughput (req/s) | 9.89 | TBD |
| Error rate (and status codes seen) | 0.00 % (1180 × 201, 20 × 200 for CSRF/login) | TBD |
| Population create avg / p95 (ms) | 12.19 / 18.84 | TBD |
| History create avg / p95 (ms) | 9.39 / 15.98 | TBD |
| All requests avg / p95 (ms) | 12.23 / 18.08 | TBD |
| Thresholds passed? | Yes | TBD |

## 4. Bottleneck analysis

Record evidence, not assumptions:

- Slowest endpoint(s) and their p95: TBD
- `EXPLAIN (ANALYZE, BUFFERS)` of the slowest query, captured from the same data set:

  ```sql
  -- TBD: paste the plan here
  ```

- Application/database resource usage during the run (`docker stats`, Hikari pool
  saturation, GC): TBD
- Correlated log lines (by `X-Request-Id`) for slow or failed requests: TBD

Candidate areas to check first (unverified hypotheses until measured):

- `/villages/search` and `/villages/suggest` use `%term%` patterns, which B-tree
  indexes on `name_ar`/`name_en` cannot serve; a `pg_trgm` GIN index is a possible
  improvement.
- Village details are cached (Caffeine); compare runs with
  `QARYATI_CACHE_TYPE=none` and `caffeine` to quantify it.
- Write latency includes the audit insert and row locks in the same transaction.

## 5. Improvement (before/after)

| Item | Value |
| --- | --- |
| Change made | TBD (one change at a time, with commit hash) |
| Hypothesis and evidence that motivated it | TBD |
| Metric compared | TBD |
| Before → after | TBD → TBD |
| Conclusion | TBD |

## 6. Cleaning up synthetic data

Seed rows are tagged `SEED-`. Write runs create pending records and audit entries that
the API cannot delete. Prefer a disposable database for load tests. If the team agrees
to remove seed data from a development database, take a backup first; deleting rows
directly bypasses the audit trail and is a deliberate, manual decision.
