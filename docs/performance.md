# Qaryati — Performance testing report

**Status:** Template. No measurements have been recorded yet. Fill in every
`TBD` from real k6 runs; do not estimate or copy numbers from other projects.

Scripts, data preparation and run commands: [perf/README.md](../perf/README.md).

## 1. Environment

| Item | Value |
| --- | --- |
| Date of run | TBD |
| Git commit (`git rev-parse --short HEAD`) | TBD |
| Machine (CPU, cores, RAM, OS) | TBD |
| Docker Desktop resources (CPUs / memory) | TBD |
| Java / Spring Boot / PostgreSQL | 21 / 4.1.1 / 17 |
| How the app ran (Compose or `spring-boot:run`) | TBD |
| Profile and relevant settings (cache, rate limits, pool size) | `dev`, `QARYATI_CACHE_TYPE=TBD`, `QARYATI_RATE_LIMIT_*=TBD` |
| Seed data | TBD villages (`SEED-Village-*`), TBD alternative names, other rows: TBD |
| k6 version | TBD |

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

### 3.1 Read-heavy

| Metric | Baseline | After change |
| --- | --- | --- |
| VUs / duration | TBD | TBD |
| Throughput (req/s) | TBD | TBD |
| Error rate | TBD | TBD |
| Search avg / p95 (ms) | TBD | TBD |
| Suggest avg / p95 (ms) | TBD | TBD |
| Collection avg / p95 (ms) | TBD | TBD |
| Details avg / p95 (ms) | TBD | TBD |
| Thresholds passed? | TBD | TBD |

### 3.2 Write-oriented

| Metric | Baseline | After change |
| --- | --- | --- |
| VUs / duration | TBD | TBD |
| Throughput (req/s) | TBD | TBD |
| Error rate (and status codes seen) | TBD | TBD |
| Population create avg / p95 (ms) | TBD | TBD |
| History create avg / p95 (ms) | TBD | TBD |
| Thresholds passed? | TBD | TBD |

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
