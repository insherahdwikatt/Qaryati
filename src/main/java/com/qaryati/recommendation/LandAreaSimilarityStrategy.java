package com.qaryati.recommendation;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Computes ratio similarity {@code min / max} over positive documented land areas in km².
 */
@Component
@Order(7)
public class LandAreaSimilarityStrategy implements SimilarityDimensionStrategy {

    public static final String KEY = "landArea";
    public static final double WEIGHT = 0.05;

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
        if (!target.hasPositiveLandArea() || !candidate.hasPositiveLandArea()) {
            return DimensionEvaluation.notComparable(
                    KEY,
                    WEIGHT,
                    "Land area is missing for one or both villages."
            );
        }

        double a1 = target.landAreaKm2().doubleValue();
        double a2 = candidate.landAreaKm2().doubleValue();
        double score = Math.min(a1, a2) / Math.max(a1, a2);

        String explanation = String.format(
                Locale.ROOT,
                "Comparable land area: %.2f km² vs %.2f km².",
                a1,
                a2
        );

        return new DimensionEvaluation(
                KEY,
                true,
                score,
                WEIGHT,
                null,
                List.of(),
                explanation
        );
    }
}
