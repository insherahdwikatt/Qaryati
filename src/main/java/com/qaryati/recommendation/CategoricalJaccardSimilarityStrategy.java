package com.qaryati.recommendation;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Shared Jaccard similarity template for categorical evidence sets. Two empty sets are
 * explicitly treated as non-comparable rather than identical evidence.
 */
abstract class CategoricalJaccardSimilarityStrategy implements SimilarityDimensionStrategy {

    private final String key;
    private final double weight;
    private final String displayName;

    protected CategoricalJaccardSimilarityStrategy(String key, double weight, String displayName) {
        this.key = key;
        this.weight = weight;
        this.displayName = displayName;
    }

    protected abstract Set<String> extractCategories(VillageFeatureProfile profile);

    @Override
    public final String dimensionKey() {
        return key;
    }

    @Override
    public final double baseWeight() {
        return weight;
    }

    @Override
    public final DimensionEvaluation evaluate(
            VillageFeatureProfile target,
            VillageFeatureProfile candidate
    ) {
        Set<String> targetSet = extractCategories(target);
        Set<String> candidateSet = extractCategories(candidate);

        if (targetSet.isEmpty() || candidateSet.isEmpty()) {
            return DimensionEvaluation.notComparable(
                    key,
                    weight,
                    "Approved " + displayName + " categories are missing for one or both villages."
            );
        }

        TreeSet<String> intersection = new TreeSet<>(targetSet);
        intersection.retainAll(candidateSet);

        TreeSet<String> union = new TreeSet<>(targetSet);
        union.addAll(candidateSet);

        double score = (double) intersection.size() / (double) union.size();
        List<String> shared = List.copyOf(intersection);

        String explanation;
        if (shared.isEmpty()) {
            explanation = String.format(
                    Locale.ROOT,
                    "No shared approved %s categories (%d compared across both villages).",
                    displayName,
                    union.size()
            );
        } else {
            explanation = String.format(
                    Locale.ROOT,
                    "Shares %d of %d approved %s categories: %s.",
                    shared.size(),
                    union.size(),
                    displayName,
                    String.join(", ", shared)
            );
        }

        return new DimensionEvaluation(
                key,
                true,
                score,
                weight,
                null,
                shared,
                explanation
        );
    }
}
