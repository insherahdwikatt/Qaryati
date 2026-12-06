package com.qaryati.recommendation;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
@Order(4)
public class HistoricalCharacteristicsSimilarityStrategy extends CategoricalJaccardSimilarityStrategy {

    public static final String KEY = "historicalCharacteristics";
    public static final double WEIGHT = 0.15;

    public HistoricalCharacteristicsSimilarityStrategy() {
        super(KEY, WEIGHT, "historical");
    }

    @Override
    protected Set<String> extractCategories(VillageFeatureProfile profile) {
        return profile.historyTypes();
    }
}
