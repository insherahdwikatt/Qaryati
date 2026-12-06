package com.qaryati.recommendation;

import java.util.List;

/**
 * Strategy contract for evaluating one independent similarity dimension between a target
 * village and a candidate village. Missing or incomparable features must return a
 * non-comparable evaluation ({@code comparable = false, score = null}) rather than zero.
 */
public interface SimilarityDimensionStrategy {

    String dimensionKey();

    double baseWeight();

    DimensionEvaluation evaluate(VillageFeatureProfile target, VillageFeatureProfile candidate);

    record DimensionEvaluation(
            String dimension,
            boolean comparable,
            Double score,
            double baseWeight,
            Double distanceKm,
            List<String> sharedValues,
            String explanation
    ) {
        public static DimensionEvaluation notComparable(
                String dimension,
                double baseWeight,
                String reason
        ) {
            return new DimensionEvaluation(
                    dimension,
                    false,
                    null,
                    baseWeight,
                    null,
                    List.of(),
                    reason
            );
        }
    }
}
