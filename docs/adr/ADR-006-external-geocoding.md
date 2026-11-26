# ADR-006: External geocoding provider and resilience strategy

- Status: Implemented; provider choice and limits are provisional pending team confirmation
- Date: 2026-11-26

## Context

FR-06 and architecture.md §10 require at least one external geographic API, accessed
through a provider-independent interface, with configured timeouts, defined retry
behaviour, respect for provider rate limits, caching where useful, and validation
before anything is accepted as village data. database.md §8 states that external
responses must never be treated as automatically verified. Village coordinates are
optional (V1) and today are entered manually by administrators.

The operation is low-volume and administrator-driven: an administrator asks for
coordinate suggestions for one village and decides whether to apply one.

## Considered options

| Option | Pros | Cons |
| --- | --- | --- |
| **OpenStreetMap Nominatim (public instance)** | No API key or contract; good coverage of Palestinian localities with Arabic names; open data (ODbL) | Strict usage policy (≤ 1 request/second, identifying User-Agent, caching expected); no SLA; occasional 5xx/timeouts |
| Google Geocoding / Mapbox | SLA, higher limits | API key and billing to manage; licensing restricts storing results; secret management |
| Self-hosted Nominatim/Photon | No external limits | Large import and operations effort, out of scope for the project |
| No external provider | Simplest | Does not meet FR-06 |

## Decision

1. **Port and adapter.** New module `com.qaryati.geography` defines `GeocodingProvider`
   (`name()`, `search(text, limit)`). `NominatimGeocodingProvider` is the only adapter.
   Callers depend on the port; tests substitute a mock. Swapping providers needs a new
   adapter and bean only.
2. **HTTP client.** Spring `RestClient` over `SimpleClientHttpRequestFactory` with
   connect timeout **2 s** and read timeout **5 s** (`qaryati.geocoding.*`).
3. **Retry.** At most **3 attempts in total**, only for transient failures: HTTP 5xx and
   I/O errors including timeouts. Exponential backoff 500 ms → 1 s (×2, capped at 4 s).
   4xx responses (including 429 throttling) and malformed JSON are **not** retried:
   repeating them cannot succeed and would violate the provider policy. Worst case per
   lookup ≈ 3 × 5 s + 1.5 s backoff; acceptable for an interactive admin action.
4. **Rate limit.** A process-wide limiter spaces every outbound attempt (retries included)
   at least **1 s** apart, per Nominatim policy. A caller that would wait more than 5 s
   fails fast with 503 instead of queueing threads.
5. **Caching.** Successful lookups, including empty results, are cached in Caffeine for
   **24 h** (max 1000 queries), keyed by provider and normalized query text. Failures are
   never cached. The cache is in-memory per instance; lookups are cheap to repeat.
6. **Validation.** Candidates without a place ID, with unparsable or out-of-range
   coordinates, or outside a configured regional bounding box (lon 34.20–35.95,
   lat 29.40–33.40, covering historic Palestine) are discarded. The same box is sent to
   Nominatim as a bounded `viewbox`.
7. **Graceful failure.** Every provider failure surfaces as `ServiceUnavailableException`
   → **503** ProblemDetail with a constant, safe detail, `Retry-After: 30` and the
   request ID. Provider error bodies are never returned or logged. The application and
   all other endpoints keep working. `qaryati.geocoding.enabled=false` turns the feature
   off (also 503).
8. **Human-in-the-loop apply.** `GET /api/v1/villages/{id}/geocode` (ADMINISTRATOR)
   returns suggestions with the distance from any current coordinates; nothing is
   written. `POST /api/v1/villages/{id}/geocode/apply` (ADMINISTRATOR + CSRF) takes only a
   `placeId`; the server re-resolves the (cached) suggestions and applies the
   **provider's** coordinates, never client-supplied ones. The update goes through
   `VillageService.applyCoordinates`, which locks the row, evicts the village-details
   cache and writes an `UPDATE` audit record whose change summary includes
   `coordinateSource` (e.g. `nominatim:12345`) in the same transaction. Re-applying the
   same coordinates is a no-op without a new audit record.
9. **Privacy.** Only the village name is sent. The User-Agent is configurable
   (`QARYATI_GEOCODING_USER_AGENT`); operators should add contact details there or in
   `QARYATI_GEOCODING_CONTACT_EMAIL` as the Nominatim policy requests. Tests never call
   the real service; the test profile points the client at an unroutable address.

## Consequences

- FR-06 is met with a replaceable provider and documented resilience settings.
- Applied coordinates are attributable (actor, time, provider and place ID) but remain
  provider suggestions accepted by an administrator, not independently verified facts.
- Throughput is intentionally limited to 1 lookup/second per instance; bulk geocoding of
  all villages would need a batch job or a different provider and is out of scope.
- Limits are per instance (in-memory limiter and cache). Running several instances
  against the public Nominatim service would need a shared limiter.
- No schema change: the provenance of applied coordinates lives in the audit log rather
  than in new village columns. A dedicated column could be added later if reads need it.

## Verification

`NominatimGeocodingProviderTest` (MockRestServiceServer and a real slow socket),
`MinIntervalRateLimiterTest`, `GeocodingServiceTest` (mocked provider: caching, fallback,
timeout, unexpected failure, validation, apply) and `GeocodeApiTest` (security, 503
format, audited apply, CSRF and validation) cover the behaviour above.
