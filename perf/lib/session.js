// Session + CSRF helpers shared by the k6 scenarios.
// k6 keeps a cookie jar per VU, so JSESSIONID is handled automatically.
import http from 'k6/http';
import { check, fail } from 'k6';

export const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';

export function csrfToken() {
  const res = http.get(`${BASE_URL}/api/v1/auth/csrf`, { tags: { name: 'GET /auth/csrf' } });
  if (!check(res, { 'csrf 200': (r) => r.status === 200 })) fail(`csrf failed: ${res.status}`);
  return res.json('token');
}

// csrf -> login (form) -> csrf again (login rotates the token). Returns the fresh token.
export function login(username, password) {
  const token = csrfToken();
  const res = http.post(`${BASE_URL}/api/v1/auth/login`, { username, password }, {
    headers: { 'X-CSRF-TOKEN': token },
    tags: { name: 'POST /auth/login' },
  });
  if (!check(res, { 'login 200': (r) => r.status === 200 })) fail(`login failed: ${res.status}`);
  return csrfToken();
}

export function jsonWrite(method, path, body, token, name) {
  return http.request(method, `${BASE_URL}${path}`, JSON.stringify(body), {
    headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': token },
    tags: { name },
  });
}
