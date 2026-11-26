// Read-heavy scenario: village search, suggestions, collection paging and details.
// Public endpoints only; no credentials needed. Expects the dev seed data (SEED-Village-0001..2000).
//
//   k6 run perf/read-heavy.js
//   k6 run -e BASE_URL=http://localhost:8080 -e VUS=50 -e DURATION=2m perf/read-heavy.js
import http from 'k6/http';
import { check, sleep } from 'k6';
import { BASE_URL } from './lib/session.js';

const VUS = Number(__ENV.VUS || 20);
const SEED_COUNT = Number(__ENV.SEED_COUNT || 2000);

export const options = {
  scenarios: {
    read_heavy: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: __ENV.RAMP || '30s', target: VUS },
        { duration: __ENV.DURATION || '2m', target: VUS },
        { duration: '15s', target: 0 },
      ],
      gracefulRampDown: '10s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{name:GET /villages/search}': ['p(95)<500'],
    'http_req_duration{name:GET /villages/{id}}': ['p(95)<200'],
    checks: ['rate>0.99'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

function pad(n) { return String(n).padStart(4, '0'); }
function randomInt(max) { return Math.floor(Math.random() * max) + 1; }

export function setup() {
  const res = http.get(`${BASE_URL}/api/v1/villages/search?q=SEED-Village&size=1`);
  check(res, { 'seed data present': (r) => r.status === 200 && r.json('totalElements') > 0 });
}

export default function () {
  // 1. Search by a (partial) seeded name, the most expensive read.
  const term = `SEED-Village-${pad(randomInt(SEED_COUNT)).slice(0, 3)}`;
  const search = http.get(`${BASE_URL}/api/v1/villages/search?q=${encodeURIComponent(term)}&size=20&sort=nameEn`,
    { tags: { name: 'GET /villages/search' } });
  check(search, { 'search 200': (r) => r.status === 200 });
  const ids = search.status === 200 ? search.json('content.#.id') || [] : [];

  // 2. Native-SQL autocomplete over primary + alternative names.
  const suggest = http.get(`${BASE_URL}/api/v1/villages/suggest?q=${encodeURIComponent('SEED-Alt-0' + randomInt(9))}`,
    { tags: { name: 'GET /villages/suggest' } });
  check(suggest, { 'suggest 200': (r) => r.status === 200 });

  // 3. Paged collection.
  const page = http.get(`${BASE_URL}/api/v1/villages?page=${randomInt(50) - 1}&size=20`,
    { tags: { name: 'GET /villages' } });
  check(page, { 'collection 200': (r) => r.status === 200 });

  // 4. Details for a few results (cache-friendly in the app).
  for (const id of ids.slice(0, 3)) {
    const details = http.get(`${BASE_URL}/api/v1/villages/${id}`, { tags: { name: 'GET /villages/{id}' } });
    check(details, { 'details 200': (r) => r.status === 200 });
  }
  sleep(Number(__ENV.THINK_TIME || 1));
}
