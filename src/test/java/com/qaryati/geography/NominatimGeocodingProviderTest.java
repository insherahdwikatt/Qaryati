package com.qaryati.geography;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.ExpectedCount.times;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

import com.qaryati.shared.ServiceUnavailableException;
import com.sun.net.httpserver.HttpServer;
import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/** Resilience of the Nominatim client without any real network traffic to OpenStreetMap. */
class NominatimGeocodingProviderTest {
    private static final String BODY = """
            [{"place_id": 101, "lat": "32.2211", "lon": "35.2544", "display_name": "Synthetic A",
              "category": "place", "type": "village", "importance": 0.41, "extra": "ignored"},
             {"place_id": 102, "lat": "not-a-number", "lon": "35.1", "display_name": "Broken"},
             {"place_id": 103, "lat": "95.0", "lon": "35.1", "display_name": "Out of range"}]
            """;

    final List<Duration> sleeps = new ArrayList<>();
    RestClient.Builder builder;
    MockRestServiceServer server;

    GeocodingProperties properties(String baseUrl, int attempts, Duration readTimeout) {
        return new GeocodingProperties(true, baseUrl, "Qaryati-test/1.0", "", Duration.ofMillis(500), readTimeout,
                attempts, Duration.ofMillis(500), 2.0, Duration.ofSeconds(4), Duration.ZERO, Duration.ofSeconds(5),
                Duration.ofHours(1), 100, 5, new BigDecimal("34.2"), new BigDecimal("33.4"),
                new BigDecimal("35.95"), new BigDecimal("29.4"));
    }

    NominatimGeocodingProvider provider(int attempts) {
        GeocodingProperties properties = properties("https://nominatim.test", attempts, Duration.ofSeconds(1));
        return new NominatimGeocodingProvider(builder, properties,
                new MinIntervalRateLimiter(Duration.ZERO, Duration.ofSeconds(1), System::nanoTime, sleeps::add), sleeps::add);
    }

    @BeforeEach
    void setUp() {
        builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
    }

    @Test
    void mapsValidPlacesAndSendsPolicyCompliantRequest() {
        NominatimGeocodingProvider provider = provider(3);
        server.expect(once(), requestTo(org.hamcrest.Matchers.startsWith("https://nominatim.test/search?q=")))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("User-Agent", "Qaryati-test/1.0"))
                .andExpect(queryParam("format", "jsonv2"))
                .andExpect(queryParam("limit", "5"))
                .andExpect(queryParam("bounded", "1"))
                .andRespond(withSuccess(BODY, MediaType.APPLICATION_JSON));

        List<GeocodingCandidate> result = provider.search("قرية", 5);

        assertEquals(1, result.size(), "malformed and out-of-range coordinates are dropped");
        GeocodingCandidate candidate = result.getFirst();
        assertEquals("101", candidate.placeId());
        assertEquals(new BigDecimal("32.2211"), candidate.latitude());
        assertEquals(new BigDecimal("35.2544"), candidate.longitude());
        server.verify();
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void retriesServerErrorsWithExponentialBackoffThenSucceeds() {
        NominatimGeocodingProvider provider = provider(3);
        server.expect(times(2), requestTo(org.hamcrest.Matchers.startsWith("https://nominatim.test/search")))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(once(), requestTo(org.hamcrest.Matchers.startsWith("https://nominatim.test/search")))
                .andRespond(withSuccess(BODY, MediaType.APPLICATION_JSON));

        assertEquals(1, provider.search("x", 5).size());
        assertEquals(List.of(Duration.ofMillis(500), Duration.ofMillis(1000)), sleeps);
        server.verify();
    }

    @Test
    void retriesTimeoutsAndGivesUpAfterMaxAttempts() {
        NominatimGeocodingProvider provider = provider(3);
        server.expect(times(3), requestTo(org.hamcrest.Matchers.startsWith("https://nominatim.test/search")))
                .andRespond(withException(new SocketTimeoutException("Read timed out")));

        ServiceUnavailableException failure = assertThrows(ServiceUnavailableException.class, () -> provider.search("x", 5));
        assertEquals(NominatimGeocodingProvider.UNAVAILABLE, failure.getMessage());
        assertEquals(2, sleeps.size(), "no sleep after the final attempt");
        server.verify();
    }

    @Test
    void persistentServerErrorsBecomeServiceUnavailable() {
        NominatimGeocodingProvider provider = provider(2);
        server.expect(times(2), requestTo(org.hamcrest.Matchers.startsWith("https://nominatim.test/search")))
                .andRespond(withServerError());
        assertThrows(ServiceUnavailableException.class, () -> provider.search("x", 5));
        server.verify();
    }

    @Test
    void clientErrorsIncludingThrottlingAreNotRetried() {
        NominatimGeocodingProvider provider = provider(3);
        server.expect(once(), requestTo(org.hamcrest.Matchers.startsWith("https://nominatim.test/search")))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
        assertThrows(ServiceUnavailableException.class, () -> provider.search("x", 5));
        server.verify();
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void malformedJsonIsNotRetried() {
        NominatimGeocodingProvider provider = provider(3);
        server.expect(once(), requestTo(org.hamcrest.Matchers.startsWith("https://nominatim.test/search")))
                .andRespond(withSuccess("{not json", MediaType.APPLICATION_JSON));
        assertThrows(ServiceUnavailableException.class, () -> provider.search("x", 5));
        server.verify();
    }

    @Test
    void configuredReadTimeoutAbortsASlowProvider() throws Exception {
        AtomicInteger received = new AtomicInteger();
        HttpServer slow = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        slow.createContext("/search", exchange -> {
            received.incrementAndGet();
            try { Thread.sleep(2_000); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        slow.setExecutor(java.util.concurrent.Executors.newCachedThreadPool());
        slow.start();
        try {
            GeocodingProperties properties = properties("http://127.0.0.1:" + slow.getAddress().getPort(), 2,
                    Duration.ofMillis(200));
            SimpleClientHttpRequestFactory requests = new SimpleClientHttpRequestFactory();
            requests.setConnectTimeout(properties.connectTimeout());
            requests.setReadTimeout(properties.readTimeout());
            NominatimGeocodingProvider provider = new NominatimGeocodingProvider(
                    RestClient.builder().requestFactory(requests), properties,
                    new MinIntervalRateLimiter(Duration.ZERO, Duration.ofSeconds(1), System::nanoTime, sleeps::add),
                    sleeps::add);

            long started = System.nanoTime();
            assertThrows(ServiceUnavailableException.class, () -> provider.search("x", 5));
            long elapsedMs = (System.nanoTime() - started) / 1_000_000;

            assertEquals(2, received.get(), "a timeout is transient and retried once");
            assertTrue(elapsedMs < 1_500, "both attempts must time out well before the 2s response: " + elapsedMs);
        } finally {
            slow.stop(0);
        }
    }
}
