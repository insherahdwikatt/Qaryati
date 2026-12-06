package com.qaryati.recommendation;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
@Order(3)
public class CulturalHeritageSimilarityStrategy extends CategoricalJaccardSimilarityStrategy {

    public static final String KEY = "culturalHeritage";
    public static final double WEIGHT = 0.15;

    public CulturalHeritageSimilarityStrategy() {
        super(KEY, WEIGHT, "cultural heritage");
    }

    @Override
    protected Set<String> extractCategories(VillageFeatureProfile profile) {
        return profile.heritageTypes();
    }
}
