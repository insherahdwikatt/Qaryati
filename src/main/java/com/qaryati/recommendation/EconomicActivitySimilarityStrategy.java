package com.qaryati.recommendation;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
@Order(2)
public class EconomicActivitySimilarityStrategy extends CategoricalJaccardSimilarityStrategy {

    public static final String KEY = "economicActivities";
    public static final double WEIGHT = 0.20;

    public EconomicActivitySimilarityStrategy() {
        super(KEY, WEIGHT, "economic activity");
    }

    @Override
    protected Set<String> extractCategories(VillageFeatureProfile profile) {
        return profile.economicActivityTypes();
    }
}
