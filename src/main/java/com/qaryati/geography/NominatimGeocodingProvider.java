package com.qaryati.geography;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.qaryati.shared.ServiceUnavailableException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * OpenStreetMap Nominatim search client.
 *
 * <ul>
 *   <li>Connect/read timeouts come from the request factory configured in {@link GeocodingConfig}.</li>
 *   <li>Retries only transient failures: HTTP 5xx and I/O errors (including timeouts), at most
 *       {@code maxAttempts} in total, with exponential backoff. 4xx (including 429) and malformed
 *       responses are not retried.</li>
 *   <li>Every attempt, including retries, passes the 1 request/second limiter.</li>
 *   <li>All failures surface as {@link ServiceUnavailableException}; nothing provider-specific leaks.</li>
 * </ul>
 */
public class NominatimGeocodingProvider implements GeocodingProvider {
    private static final Logger log = LoggerFactory.getLogger(NominatimGeocodingProvider.class);
    static final String UNAVAILABLE = "The geocoding provider is temporarily unavailable.";

    private final RestClient client;
    private final GeocodingProperties properties;
    private final MinIntervalRateLimiter limiter;
    private final Sleeper sleeper;

    NominatimGeocodingProvider(RestClient.Builder builder, GeocodingProperties properties,
            MinIntervalRateLimiter limiter, Sleeper sleeper) {
        this.client = builder.baseUrl(properties.baseUrl())
                .defaultHeader(HttpHeaders.USER_AGENT, properties.userAgent())
                .defaultHeader(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .build();
        this.properties = properties;
        this.limiter = limiter;
        this.sleeper = sleeper;
    }

    @Override
    public String name() {
        return "nominatim";
    }

    @Override
    public List<GeocodingCandidate> search(String text, int limit) {
        Duration backoff = properties.initialBackoff();
        RuntimeException last = null;
        for (int attempt = 1; attempt <= properties.maxAttempts(); attempt++) {
            limiter.acquire();
            try {
                return map(request(text, limit));
            } catch (HttpServerErrorException | ResourceAccessException transientFailure) {
                last = transientFailure;
                log.warn("Geocoding attempt {}/{} failed transiently: {}", attempt, properties.maxAttempts(),
                        describe(transientFailure));
            } catch (HttpClientErrorException rejected) {
                log.warn("Geocoding request rejected by provider with status {}", rejected.getStatusCode().value());
                throw new ServiceUnavailableException(UNAVAILABLE, rejected);
            } catch (RestClientException invalid) {
                log.warn("Geocoding response could not be processed: {}", invalid.getClass().getSimpleName());
                throw new ServiceUnavailableException(UNAVAILABLE, invalid);
            }
            if (attempt < properties.maxAttempts()) {
                pause(backoff);
                backoff = next(backoff);
            }
        }
        throw new ServiceUnavailableException(UNAVAILABLE, last);
    }

    private Place[] request(String text, int limit) {
        return client.get().uri(uri -> {
            uri.path("/search").queryParam("q", text).queryParam("format", "jsonv2")
                    .queryParam("limit", limit).queryParam("accept-language", "ar,en")
                    .queryParam("viewbox", properties.viewbox()).queryParam("bounded", 1);
            if (properties.contactEmail() != null && !properties.contactEmail().isBlank()) {
                uri.queryParam("email", properties.contactEmail());
            }
            return uri.build();
        }).retrieve().body(Place[].class);
    }

    private static List<GeocodingCandidate> map(Place[] places) {
        if (places == null) return List.of();
        return Arrays.stream(places).filter(Objects::nonNull).map(Place::toCandidate)
                .filter(Objects::nonNull).filter(GeocodingCandidate::hasValidCoordinates).toList();
    }

    private Duration next(Duration backoff) {
        Duration grown = Duration.ofNanos((long) (backoff.toNanos() * properties.backoffMultiplier()));
        return grown.compareTo(properties.maxBackoff()) > 0 ? properties.maxBackoff() : grown;
    }

    private void pause(Duration backoff) {
        try {
            sleeper.sleep(backoff);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new ServiceUnavailableException(UNAVAILABLE, interrupted);
        }
    }

    private static String describe(RuntimeException failure) {
        return failure instanceof HttpServerErrorException server
                ? "HTTP " + server.getStatusCode().value()
                : failure.getClass().getSimpleName()
                        + (failure.getCause() == null ? "" : " (" + failure.getCause().getClass().getSimpleName() + ")");
    }

    /** Subset of Nominatim's jsonv2 search result. Coordinates arrive as strings. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    record Place(@JsonProperty("place_id") String placeId, @JsonProperty("lat") String lat,
            @JsonProperty("lon") String lon, @JsonProperty("display_name") String displayName,
            @JsonProperty("category") String category, @JsonProperty("type") String type,
            @JsonProperty("importance") Double importance) {
        GeocodingCandidate toCandidate() {
            try {
                return new GeocodingCandidate(placeId, displayName, new BigDecimal(lat), new BigDecimal(lon),
                        category, type, importance);
            } catch (RuntimeException malformed) {
                return null;
            }
        }
    }
}
