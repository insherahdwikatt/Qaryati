package com.qaryati.geography;

import java.util.List;

/**
 * Provider-independent geocoding port. Implementations own HTTP, resilience and response
 * mapping; they must throw {@link com.qaryati.shared.ServiceUnavailableException} for any
 * provider failure rather than leaking client exceptions.
 */
public interface GeocodingProvider {
    /** Stable short identifier recorded as the coordinate source, e.g. "nominatim". */
    String name();

    List<GeocodingCandidate> search(String text, int limit);
}
