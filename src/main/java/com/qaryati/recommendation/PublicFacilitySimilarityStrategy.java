package com.qaryati.recommendation;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Set;

@Component
@Order(5)
public class PublicFacilitySimilarityStrategy extends CategoricalJaccardSimilarityStrategy {

    public static final String KEY = "publicFacilities";
    public static final double WEIGHT = 0.10;

    public PublicFacilitySimilarityStrategy() {
        super(KEY, WEIGHT, "public facility");
    }

    @Override
    protected Set<String> extractCategories(VillageFeatureProfile profile) {
        return profile.facilityTypes();
    }
}
