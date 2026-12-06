package com.qaryati.recommendation;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/villages")
@Tag(name = "Recommendations", description = "Explainable content-based village similarity recommendations")
public class RecommendationController {

    private final RecommendationService recommendationService;

    public RecommendationController(RecommendationService recommendationService) {
        this.recommendationService = recommendationService;
    }

    @GetMapping("/{villageId}/recommendations")
    @Operation(
            summary = "Recommend similar villages",
            description = "Returns deterministic, explainable content-based recommendations based exclusively on "
                    + "approved workflow-managed evidence and geographic attributes. Scores represent weighted "
                    + "feature overlap rather than probabilities or factual accuracy."
    )
    public VillageRecommendationsResponse getRecommendations(
            @PathVariable @Positive Long villageId,
            @RequestParam(defaultValue = "5") @Min(1) @Max(20) Integer limit
    ) {
        return recommendationService.recommend(villageId, limit);
    }
}
