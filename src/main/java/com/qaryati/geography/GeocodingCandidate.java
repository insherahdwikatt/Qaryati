package com.qaryati.geography;

import java.math.BigDecimal;

/** One provider suggestion. Never automatically treated as verified village data. */
public record GeocodingCandidate(String placeId, String displayName, BigDecimal latitude, BigDecimal longitude,
        String category, String type, Double importance) {

    boolean hasValidCoordinates() {
        return placeId != null && !placeId.isBlank() && latitude != null && longitude != null
                && latitude.abs().compareTo(BigDecimal.valueOf(90)) <= 0
                && longitude.abs().compareTo(BigDecimal.valueOf(180)) <= 0;
    }
}
