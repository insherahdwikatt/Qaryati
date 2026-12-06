package com.qaryati.recommendation;

import com.qaryati.shared.GeoDistance;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

/**
 * Pure, persistence-free scoring and ranking engine for content-based village recommendations.
 * Combines independent {@link SimilarityDimensionStrategy} evaluations, dynamically re-normalizes
 * weights across comparable dimensions only, enforces minimum evidence coverage, and applies
 * deterministic tie-breaking.
 */
@Component
public class RecommendationScorer {

    public static final int MIN_COMPARABLE_DIMENSIONS = 2;
    public static final double MIN_EVIDENCE_COVERAGE = 0.25;
    public static final String DISCLAIMER =
            "Similarity scores reflect weighted overlap across currently approved village evidence "
                    + "and are not probabilities or guarantees of factual accuracy.";

    private static final double EPSILON = 1e-9;

    private final List<SimilarityDimensionStrategy> strategies;

    public RecommendationScorer(List<SimilarityDimensionStrategy> strategies) {
        if (strategies == null || strategies.isEmpty()) {
            throw new IllegalArgumentException("At least one similarity strategy is required.");
        }
        this.strategies = List.copyOf(strategies);
    }

    public static RecommendationScorer withDefaultStrategies() {
        return new RecommendationScorer(List.of(
                new GeographicDistanceSimilarityStrategy(),
                new EconomicActivitySimilarityStrategy(),
                new CulturalHeritageSimilarityStrategy(),
                new HistoricalCharacteristicsSimilarityStrategy(),
                new PublicFacilitySimilarityStrategy(),
                new PopulationSimilarityStrategy(),
                new LandAreaSimilarityStrategy()
        ));
    }

    public record PairEvaluation(
            boolean sufficientEvidence,
            Double similarityScore,
            Double distanceKm,
            int comparableDimensions,
            int totalDimensions,
            double evidenceCoverage,
            List<VillageRecommendationsResponse.SharedCharacteristic> sharedCharacteristics,
            List<VillageRecommendationsResponse.DimensionScore> dimensionScores,
            List<String> explanations
    ) {
    }

    /**
     * Evaluates similarity between a target village and a single candidate village.
     * Exposes exact scores (including {@code 0.0} for completely disjoint comparable features)
     * and explicit {@code sufficientEvidence} status.
     */
    public PairEvaluation evaluatePair(
            VillageFeatureProfile target,
            VillageFeatureProfile candidate
    ) {
        List<SimilarityDimensionStrategy.DimensionEvaluation> evaluations =
                new ArrayList<>(strategies.size());

        int comparableCount = 0;
        double comparableWeight = 0.0;
        Double distanceKm = null;

        for (SimilarityDimensionStrategy strategy : strategies) {
            var evaluation = strategy.evaluate(target, candidate);
            evaluations.add(evaluation);
            if (evaluation.comparable() && evaluation.score() != null) {
                comparableCount++;
                comparableWeight += evaluation.baseWeight();
            }
            if (evaluation.distanceKm() != null) {
                distanceKm = evaluation.distanceKm();
            }
        }

        double totalWeight = strategies.stream()
                .mapToDouble(SimilarityDimensionStrategy::baseWeight)
                .sum();
        double evidenceCoverage = totalWeight > 0.0
                ? GeoDistance.round(comparableWeight / totalWeight, 4)
                : 0.0;

        boolean sufficientEvidence = comparableCount >= MIN_COMPARABLE_DIMENSIONS
                && evidenceCoverage + EPSILON >= MIN_EVIDENCE_COVERAGE;

        List<VillageRecommendationsResponse.DimensionScore> dimensionScores =
                new ArrayList<>(evaluations.size());
        List<VillageRecommendationsResponse.SharedCharacteristic> sharedCharacteristics =
                new ArrayList<>();
        List<String> explanations = new ArrayList<>();

        double weightedSum = 0.0;
        for (var eval : evaluations) {
            Double effectiveWeight = null;
            Double roundedScore = null;
            if (eval.comparable() && eval.score() != null && comparableWeight > 0.0) {
                double normalizedWeight = eval.baseWeight() / comparableWeight;
                weightedSum += normalizedWeight * eval.score();
                effectiveWeight = GeoDistance.round(normalizedWeight, 4);
                roundedScore = GeoDistance.round(eval.score(), 4);
            }
            dimensionScores.add(new VillageRecommendationsResponse.DimensionScore(
                    eval.dimension(),
                    eval.comparable(),
                    roundedScore,
                    eval.baseWeight(),
                    effectiveWeight,
                    eval.explanation()
            ));
            if (eval.comparable() && !eval.sharedValues().isEmpty()) {
                sharedCharacteristics.add(new VillageRecommendationsResponse.SharedCharacteristic(
                        eval.dimension(),
                        eval.sharedValues()
                ));
            }
        }

        Double similarityScore = comparableCount == 0
                ? null
                : GeoDistance.round(Math.max(0.0, Math.min(1.0, weightedSum)), 4);

        // Build concise explanations ordered by strongest positive contributions.
        evaluations.stream()
                .filter(e -> e.comparable() && e.score() != null && e.score() > 0.0)
                .sorted(Comparator
                        .comparingDouble((SimilarityDimensionStrategy.DimensionEvaluation e) ->
                                e.baseWeight() * e.score())
                        .reversed()
                        .thenComparing(SimilarityDimensionStrategy.DimensionEvaluation::dimension))
                .forEach(e -> explanations.add(e.explanation()));

        if (target.governorateId() != null
                && Objects.equals(target.governorateId(), candidate.governorateId())) {
            String govName = target.governorateNameEn() != null && !target.governorateNameEn().isBlank()
                    ? target.governorateNameEn()
                    : target.governorateNameAr();
            explanations.add("Located in the same governorate (" + govName + ").");
        }

        if (explanations.isEmpty() && comparableCount > 0) {
            explanations.add("Comparable approved evidence exists across " + comparableCount
                    + " dimensions, with no overlapping characteristics.");
        }

        return new PairEvaluation(
                sufficientEvidence,
                similarityScore,
                distanceKm,
                comparableCount,
                strategies.size(),
                evidenceCoverage,
                List.copyOf(sharedCharacteristics),
                List.copyOf(dimensionScores),
                List.copyOf(explanations)
        );
    }

    /**
     * Ranks eligible candidate villages deterministically for the target village.
     * Excludes the target village itself, candidates failing minimum evidence coverage,
     * and candidates with zero similarity score.
     */
    public VillageRecommendationsResponse recommend(
            VillageFeatureProfile target,
            List<VillageFeatureProfile> allVisibleProfiles,
            int limit
    ) {
        int evaluatedCandidates = 0;
        int excludedForInsufficientEvidence = 0;
        List<VillageRecommendationsResponse.RecommendedVillage> ranked = new ArrayList<>();

        for (VillageFeatureProfile candidate : allVisibleProfiles) {
            if (Objects.equals(target.villageId(), candidate.villageId())) {
                continue;
            }
            evaluatedCandidates++;

            PairEvaluation eval = evaluatePair(target, candidate);
            if (!eval.sufficientEvidence()) {
                excludedForInsufficientEvidence++;
                continue;
            }
            if (eval.similarityScore() == null || eval.similarityScore() <= 0.0) {
                continue;
            }

            ranked.add(new VillageRecommendationsResponse.RecommendedVillage(
                    candidate.villageId(),
                    candidate.governorateId(),
                    candidate.governorateNameAr(),
                    candidate.governorateNameEn(),
                    candidate.nameAr(),
                    candidate.nameEn(),
                    eval.similarityScore(),
                    eval.distanceKm(),
                    eval.comparableDimensions(),
                    eval.totalDimensions(),
                    eval.evidenceCoverage(),
                    eval.sharedCharacteristics(),
                    eval.dimensionScores(),
                    eval.explanations()
            ));
        }

        ranked.sort(Comparator
                .comparingDouble(VillageRecommendationsResponse.RecommendedVillage::similarityScore)
                .reversed()
                .thenComparing(Comparator
                        .comparingDouble(VillageRecommendationsResponse.RecommendedVillage::evidenceCoverage)
                        .reversed())
                .thenComparing(
                        VillageRecommendationsResponse.RecommendedVillage::distanceKm,
                        Comparator.nullsLast(Comparator.naturalOrder())
                )
                .thenComparingLong(VillageRecommendationsResponse.RecommendedVillage::villageId));

        List<VillageRecommendationsResponse.RecommendedVillage> top = ranked.size() > limit
                ? List.copyOf(ranked.subList(0, limit))
                : List.copyOf(ranked);

        return new VillageRecommendationsResponse(
                target.villageId(),
                target.nameAr(),
                target.nameEn(),
                limit,
                MIN_COMPARABLE_DIMENSIONS,
                MIN_EVIDENCE_COVERAGE,
                evaluatedCandidates,
                excludedForInsufficientEvidence,
                DISCLAIMER,
                top
        );
    }
}
