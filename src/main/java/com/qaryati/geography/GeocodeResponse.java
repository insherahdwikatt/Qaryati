package com.qaryati.geography;

import java.math.BigDecimal;
import java.util.List;

/** Suggestions for an administrator to review; nothing is written until /geocode/apply. */
public record GeocodeResponse(Long villageId, String query, String provider, BigDecimal currentLatitude,
        BigDecimal currentLongitude, List<Suggestion> suggestions) {

    public record Suggestion(String placeId, String displayName, BigDecimal latitude, BigDecimal longitude,
            String category, String type, Double importance, Double distanceFromCurrentKm) {}
}
