# Load tests (k6)

Two scenarios against a locally running Qaryati instance. Results go in
[docs/performance.md](../docs/performance.md).

| Script | What it does | Auth |
| --- | --- | --- |
| `read-heavy.js` | Village search, native-SQL name suggestions, paged collection, village details | None (public) |
| `analytics-read.js` | Recommendations, 2-village comparison, historical timeline, geographic neighbor suggestions | None (public) |
| `write-oriented.js` | Login once per VU (CSRF → login → CSRF), then create pending population records and history entries | CONTRIBUTOR or ADMINISTRATOR |

## 1. Prepare data (dev profile only)

The seed runner inserts ~2000 clearly synthetic villages (`SEED-Village-0001`…),
16 synthetic governorates, alternative names for every third village and one
synthetic source. It runs only with the `dev` profile **and** `QARYATI_SEED_ENABLED=true`,
is idempotent, and never runs in `test` or `prod`.

Use a disposable database for load tests where possible: write scenarios add
rows (pending records and audit entries) that the API cannot delete.

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
$env:QARYATI_SEED_ENABLED = 'true'
$env:QARYATI_SEED_VILLAGE_COUNT = '2000'   # optional
# Raise limits for the run, otherwise the write scenario is throttled (429):
$env:QARYATI_RATE_LIMIT_WRITE_CAPACITY = '100000'
$env:QARYATI_RATE_LIMIT_LOGIN_CAPACITY = '1000'
docker compose up -d --build   # or .\mvnw.cmd spring-boot:run
```

Compose forwards these variables to the app container (see `compose.yaml`).
Disable seeding again afterwards (`QARYATI_SEED_ENABLED=false`).

For the write scenario, provision a **new** contributor account as described in
[docs/authentication.md](../docs/authentication.md). Never commit its password.

## 2. Run

```powershell
k6 run perf/read-heavy.js
k6 run -e VUS=50 -e DURATION=5m perf/read-heavy.js

$cred = Get-Credential -Message 'k6 contributor account'
k6 run -e K6_USERNAME=$($cred.UserName) -e K6_PASSWORD=$($cred.GetNetworkCredential().Password) perf/write-oriented.js
```

Common options: `BASE_URL` (default `http://localhost:8080`), `VUS`, `DURATION`,
`RAMP` (read only), `THINK_TIME` (seconds, default 1). Add
`--summary-export perf/results/<name>.json` to keep the raw summary
(`perf/results/` is git-ignored).

Each response carries `X-Request-Id`; use it to find the matching server log lines
when investigating slow or failed requests.

## Thresholds

Both scripts fail the run if more than 1% of requests fail or fewer than 99% of
checks pass. Latency thresholds (p95: search 500 ms, details 200 ms, writes 800 ms)
are starting targets for the team to confirm, not measured results.
