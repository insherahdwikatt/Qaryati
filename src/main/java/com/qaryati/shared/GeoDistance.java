package com.qaryati.shared;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Great-circle geographic distance calculations using the Haversine formula and
 * the WGS-84 mean Earth radius (6371.0088 km), matching the geocoding module.
 */
public final class GeoDistance {

    public static final double EARTH_RADIUS_KM = 6371.0088;

    private GeoDistance() {
    }

    public static boolean hasCoordinates(BigDecimal latitude, BigDecimal longitude) {
        return latitude != null && longitude != null;
    }

    /**
     * Returns the great-circle distance in kilometers, or {@code null} if any coordinate is missing.
     */
    public static Double haversineKm(
            BigDecimal lat1, BigDecimal lon1,
            BigDecimal lat2, BigDecimal lon2
    ) {
        if (!hasCoordinates(lat1, lon1) || !hasCoordinates(lat2, lon2)) {
            return null;
        }
        return haversineKm(
                lat1.doubleValue(), lon1.doubleValue(),
                lat2.doubleValue(), lon2.doubleValue()
        );
    }

    public static double haversineKm(double lat1Deg, double lon1Deg, double lat2Deg, double lon2Deg) {
        double lat1 = Math.toRadians(lat1Deg);
        double lat2 = Math.toRadians(lat2Deg);
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(lon2Deg - lon1Deg);

        double sinLat = Math.sin(dLat / 2.0);
        double sinLon = Math.sin(dLon / 2.0);
        double a = sinLat * sinLat + Math.cos(lat1) * Math.cos(lat2) * sinLon * sinLon;
        double c = 2.0 * Math.asin(Math.min(1.0, Math.sqrt(a)));
        return EARTH_RADIUS_KM * c;
    }

    public static double round(double value, int scale) {
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP).doubleValue();
    }
}
