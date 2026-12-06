package com.qaryati.recommendation;

import com.qaryati.shared.GeoDistance;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Computes geographic proximity using the Haversine formula and exponential distance decay
 * {@code exp(-d / 25.0)} scaled to Palestinian regional geography.
 */
@Component
@Order(1)
public class GeographicDistanceSimilarityStrategy implements SimilarityDimensionStrategy {

    public static final String KEY = "geographicDistance";
    public static final double WEIGHT = 0.25;
    public static final double DECAY_SCALE_KM = 25.0;

    @Override
    public String dimensionKey() {
        return KEY;
    }

    @Override
    public double baseWeight() {
        return WEIGHT;
    }

    @Override
    public DimensionEvaluation evaluate(VillageFeatureProfile target, VillageFeatureProfile candidate) {
        if (!target.hasCoordinates() || !candidate.hasCoordinates()) {
            return DimensionEvaluation.notComparable(
                    KEY,
                    WEIGHT,
                    "Geographic coordinates are missing for one or both villages."
            );
        }

        double distanceKm = GeoDistance.haversineKm(
                target.latitude(), target.longitude(),
                candidate.latitude(), candidate.longitude()
        );
        double roundedDistance = GeoDistance.round(distanceKm, 2);
        double score = Math.exp(-distanceKm / DECAY_SCALE_KM);
        score = Math.max(0.0, Math.min(1.0, score));

        String proximityLabel;
        if (distanceKm <= 10.0) {
            proximityLabel = "very close geographic proximity";
        } else if (distanceKm <= 25.0) {
            proximityLabel = "moderate geographic proximity";
        } else {
            proximityLabel = "greater geographic distance";
        }

        String explanation = String.format(
                Locale.ROOT,
                "Located %.2f km apart (%s).",
                roundedDistance,
                proximityLabel
        );

        return new DimensionEvaluation(
                KEY,
                true,
                score,
                WEIGHT,
                roundedDistance,
                List.of(),
                explanation
        );
    }
}
