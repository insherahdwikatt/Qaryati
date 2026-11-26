// Write-oriented scenario: login once per VU, then create pending population records
// and history entries for seeded villages, citing the seeded source.
//
// Prerequisites (see perf/README.md): dev seed data, a CONTRIBUTOR or ADMINISTRATOR account,
// and rate limits raised for the run (QARYATI_RATE_LIMIT_*), otherwise expect 429s.
//
//   k6 run -e K6_USERNAME=perf-contributor -e K6_PASSWORD=... perf/write-oriented.js
import http from 'k6/http';
import { check, fail, sleep } from 'k6';
import { BASE_URL, login, jsonWrite } from './lib/session.js';

const VUS = Number(__ENV.VUS || 5);
const USERNAME = __ENV.K6_USERNAME;
const PASSWORD = __ENV.K6_PASSWORD;

export const options = {
  scenarios: {
    write_oriented: {
      executor: 'constant-vus',
      vus: VUS,
      duration: __ENV.DURATION || '2m',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{name:POST /population-records}': ['p(95)<800'],
    'http_req_duration{name:POST /history-entries}': ['p(95)<800'],
    checks: ['rate>0.99'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  // Keep JSESSIONID across iterations: k6 resets each VU's cookie jar per iteration by
  // default, which drops the session and makes every write after the first fail CSRF (403).
  noCookiesReset: true,
};

export function setup() {
  if (!USERNAME || !PASSWORD) fail('Set K6_USERNAME and K6_PASSWORD (never commit them).');
  login(USERNAME, PASSWORD);
  const sources = http.get(`${BASE_URL}/api/v1/source-references?q=SEED-Source&size=1`);
  const sourceId = sources.status === 200 ? sources.json('content.0.id') : null;
  if (!sourceId) fail(`seeded source not found (status ${sources.status}); enable QARYATI_SEED_ENABLED in dev`);
  const villages = http.get(`${BASE_URL}/api/v1/villages/search?q=SEED-Village&size=100`);
  const villageIds = villages.json('content.#.id') || [];
  if (villageIds.length === 0) fail('no seeded villages found');
  return { sourceId, villageIds };
}

let token = null;

export default function (data) {
  if (token === null) token = login(USERNAME, PASSWORD); // once per VU; the jar keeps the session
  const villageId = data.villageIds[Math.floor(Math.random() * data.villageIds.length)];
  const unique = `k6 vu${__VU} it${__ITER} ${Date.now()}`;

  const population = jsonWrite('POST', `/api/v1/villages/${villageId}/population-records`, {
    sourceId: data.sourceId,
    populationValue: 100 + Math.floor(Math.random() * 5000),
    referenceYear: 1950 + Math.floor(Math.random() * 70),
    comparisonContext: `Synthetic load test; ${unique}`,
    citationDetails: 'Synthetic k6 citation',
  }, token, 'POST /population-records');
  check(population, { 'population 201': (r) => r.status === 201 });

  const history = jsonWrite('POST', `/api/v1/villages/${villageId}/history-entries`, {
    sourceId: data.sourceId,
    entryType: 'event',
    title: `Synthetic k6 entry`,
    description: `Synthetic load-test history entry (${unique}).`,
    eventYear: 1950 + Math.floor(Math.random() * 70),
  }, token, 'POST /history-entries');
  check(history, { 'history 201': (r) => r.status === 201 });

  if (population.status === 401 || history.status === 401) token = null; // session expired: log in again
  sleep(Number(__ENV.THINK_TIME || 1));
}
