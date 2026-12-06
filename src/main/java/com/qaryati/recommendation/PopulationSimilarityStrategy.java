package com.qaryati.recommendation;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * Computes normalized population-scale similarity using ratio normalization {@code min / max}
 * over unambiguous, non-superseded approved population evidence within a 5-year reference window.
 * Competing approved claims are never silently collapsed into a canonical figure.
 */
@Component
@Order(6)
public class PopulationSimilarityStrategy implements SimilarityDimensionStrategy {

    public static final String KEY = "population";
    public static final double WEIGHT = 0.10;
    public static final int MAX_REFERENCE_YEAR_GAP = 5;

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
        var p1 = target.population();
        var p2 = candidate.population();

        if (p1 == null || p2 == null || p1.latestYear() == null || p2.latestYear() == null) {
            return DimensionEvaluation.notComparable(
                    KEY,
                    WEIGHT,
                    "Approved population evidence is missing for one or both villages."
            );
        }

        if (p1.hasCompetingClaims() || p2.hasCompetingClaims()
                || !p1.hasUnambiguousValue() || !p2.hasUnambiguousValue()) {
            return DimensionEvaluation.notComparable(
                    KEY,
                    WEIGHT,
                    "Latest approved population evidence includes competing claims; no canonical figure is selected."
            );
        }

        int yearGap = Math.abs(p1.latestYear() - p2.latestYear());
        if (yearGap > MAX_REFERENCE_YEAR_GAP) {
            return DimensionEvaluation.notComparable(
                    KEY,
                    WEIGHT,
                    String.format(
                            Locale.ROOT,
                            "Latest approved population years (%d vs %d) differ by more than %d years.",
                            p1.latestYear(),
                            p2.latestYear(),
                            MAX_REFERENCE_YEAR_GAP
                    )
            );
        }

        long v1 = p1.unambiguousValue();
        long v2 = p2.unambiguousValue();
        long max = Math.max(v1, v2);
        double score = max == 0L ? 1.0 : (double) Math.min(v1, v2) / (double) max;

        String yearLabel = p1.latestYear().equals(p2.latestYear())
                ? String.valueOf(p1.latestYear())
                : p1.latestYear() + "/" + p2.latestYear();

        String explanation = String.format(
                Locale.ROOT,
                "Comparable approved population scale (%s): %,d vs %,d.",
                yearLabel,
                v1,
                v2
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
