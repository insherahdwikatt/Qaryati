package com.qaryati.recommendation;

import java.util.List;

/**
 * Public API response for explainable, content-based village recommendations.
 */
public record VillageRecommendationsResponse(
        Long targetVillageId,
        String targetNameAr,
        String targetNameEn,
        int limit,
        int minimumComparableDimensions,
        double minimumEvidenceCoverage,
        int evaluatedCandidates,
        int excludedForInsufficientEvidence,
        String disclaimer,
        List<RecommendedVillage> recommendations
) {

    public record RecommendedVillage(
            Long villageId,
            Long governorateId,
            String governorateNameAr,
            String governorateNameEn,
            String nameAr,
            String nameEn,
            double similarityScore,
            Double distanceKm,
            int comparableDimensions,
            int totalDimensions,
            double evidenceCoverage,
            List<SharedCharacteristic> sharedCharacteristics,
            List<DimensionScore> dimensionScores,
            List<String> explanations
    ) {
    }

    public record SharedCharacteristic(
            String dimension,
            List<String> values
    ) {
    }

    public record DimensionScore(
            String dimension,
            boolean comparable,
            Double score,
            double baseWeight,
            Double effectiveWeight,
            String explanation
    ) {
    }
}
