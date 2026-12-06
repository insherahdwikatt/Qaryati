package com.qaryati.recommendation;

import com.qaryati.shared.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Orchestrates read-only content-based village recommendations using a single bulk
 * feature retrieval and deterministic strategy-based scoring.
 */
@Service
public class RecommendationService {

    private final RecommendationRepository repository;
    private final RecommendationScorer scorer;

    public RecommendationService(
            RecommendationRepository repository,
            RecommendationScorer scorer
    ) {
        this.repository = repository;
        this.scorer = scorer;
    }

    @Transactional(readOnly = true)
    public VillageRecommendationsResponse recommend(Long villageId, int limit) {
        List<VillageFeatureProfile> allVisible = repository.findAllVisibleProfiles();

        VillageFeatureProfile target = allVisible.stream()
                .filter(profile -> villageId.equals(profile.villageId()))
                .findFirst()
                .orElseThrow(ResourceNotFoundException::new);

        return scorer.recommend(target, allVisible, limit);
    }
}
