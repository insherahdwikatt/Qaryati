// Read-only analytics scenario: recommendations, multi-village comparison, timeline,
// and geographic neighbor suggestions against public endpoints.
//
//   k6 run perf/analytics-read.js
//   k6 run -e BASE_URL=http://localhost:8080 -e VUS=10 -e DURATION=1m perf/analytics-read.js
import http from 'k6/http';
import { check, sleep } from 'k6';
import { BASE_URL } from './lib/session.js';

const VUS = Number(__ENV.VUS || 10);

export const options = {
  scenarios: {
    analytics_read: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: __ENV.RAMP || '15s', target: VUS },
        { duration: __ENV.DURATION || '1m', target: VUS },
        { duration: '10s', target: 0 },
      ],
      gracefulRampDown: '5s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    'http_req_duration{name:GET /villages/{id}/recommendations}': ['p(95)<400'],
    'http_req_duration{name:GET /villages/compare}': ['p(95)<300'],
    'http_req_duration{name:GET /villages/{id}/timeline}': ['p(95)<250'],
    'http_req_duration{name:GET /villages/{id}/neighbors/suggestions}': ['p(95)<250'],
    checks: ['rate>0.99'],
  },
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  const res = http.get(`${BASE_URL}/api/v1/villages?page=0&size=50`);
  check(res, { 'villages available': (r) => r.status === 200 });
  const ids = res.status === 200 ? (res.json('content.#.id') || []) : [];
  return { ids };
}

export default function (data) {
  const ids = data.ids || [];
  if (ids.length === 0) {
    sleep(1);
    return;
  }

  const pick = ids[Math.floor(Math.random() * ids.length)];

  const rec = http.get(`${BASE_URL}/api/v1/villages/${pick}/recommendations?limit=5`, {
    tags: { name: 'GET /villages/{id}/recommendations' },
  });
  check(rec, { 'recommendations 200': (r) => r.status === 200 });

  if (ids.length >= 2) {
    const a = ids[Math.floor(Math.random() * ids.length)];
    let b = ids[Math.floor(Math.random() * ids.length)];
    if (b === a) {
      b = ids[(ids.indexOf(a) + 1) % ids.length];
    }
    const cmp = http.get(`${BASE_URL}/api/v1/villages/compare?ids=${a},${b}`, {
      tags: { name: 'GET /villages/compare' },
    });
    check(cmp, { 'compare 200': (r) => r.status === 200 });
  }

  const timeline = http.get(`${BASE_URL}/api/v1/villages/${pick}/timeline`, {
    tags: { name: 'GET /villages/{id}/timeline' },
  });
  check(timeline, { 'timeline 200': (r) => r.status === 200 });

  const neighbors = http.get(`${BASE_URL}/api/v1/villages/${pick}/neighbors/suggestions?limit=5`, {
    tags: { name: 'GET /villages/{id}/neighbors/suggestions' },
  });
  check(neighbors, { 'neighbor suggestions 200': (r) => r.status === 200 });

  sleep(Number(__ENV.THINK_TIME || 1));
}
