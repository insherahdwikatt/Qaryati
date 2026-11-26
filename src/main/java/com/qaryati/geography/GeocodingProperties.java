package com.qaryati.geography;

import java.math.BigDecimal;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * External geocoding settings (prefix {@code qaryati.geocoding}). Defaults follow the public
 * Nominatim usage policy: an identifying User-Agent, at most one request per second, and caching.
 * The bounding box (west, north, east, south) restricts and validates suggestions to the region.
 */
@ConfigurationProperties("qaryati.geocoding")
public record GeocodingProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("https://nominatim.openstreetmap.org") String baseUrl,
        @DefaultValue("Qaryati-geocoder/0.1") String userAgent,
        @DefaultValue("") String contactEmail,
        @DefaultValue("2s") Duration connectTimeout,
        @DefaultValue("5s") Duration readTimeout,
        @DefaultValue("3") int maxAttempts,
        @DefaultValue("500ms") Duration initialBackoff,
        @DefaultValue("2.0") double backoffMultiplier,
        @DefaultValue("4s") Duration maxBackoff,
        @DefaultValue("1s") Duration minInterval,
        @DefaultValue("5s") Duration maxQueueWait,
        @DefaultValue("24h") Duration cacheTtl,
        @DefaultValue("1000") int cacheMaxSize,
        @DefaultValue("5") int resultLimit,
        @DefaultValue("34.20") BigDecimal boundsWest,
        @DefaultValue("33.40") BigDecimal boundsNorth,
        @DefaultValue("35.95") BigDecimal boundsEast,
        @DefaultValue("29.40") BigDecimal boundsSouth) {

    public GeocodingProperties {
        if (maxAttempts < 1 || maxAttempts > 5) throw new IllegalArgumentException("maxAttempts must be 1..5");
        if (resultLimit < 1 || resultLimit > 20) throw new IllegalArgumentException("resultLimit must be 1..20");
        if (backoffMultiplier < 1) throw new IllegalArgumentException("backoffMultiplier must be >= 1");
    }

    boolean withinBounds(GeocodingCandidate candidate) {
        return candidate.longitude().compareTo(boundsWest) >= 0 && candidate.longitude().compareTo(boundsEast) <= 0
                && candidate.latitude().compareTo(boundsSouth) >= 0 && candidate.latitude().compareTo(boundsNorth) <= 0;
    }

    String viewbox() {
        return boundsWest.toPlainString() + "," + boundsNorth.toPlainString() + ","
                + boundsEast.toPlainString() + "," + boundsSouth.toPlainString();
    }
}
