package com.qaryati.village;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/villages/{villageId}/neighbors")
@Tag(name = "Neighbor Suggestions", description = "Read-only coordinate-based nearby village suggestions")
public class NeighborSuggestionController {

    private final NeighborSuggestionService suggestionService;

    public NeighborSuggestionController(NeighborSuggestionService suggestionService) {
        this.suggestionService = suggestionService;
    }

    @GetMapping("/suggestions")
    @Operation(
            summary = "Suggest geographically nearby villages",
            description = "Returns read-only nearby village suggestions computed with Haversine distance, "
                    + "explicitly distinguishing automated coordinate suggestions from officially "
                    + "documented village_neighbors records."
    )
    public NeighborSuggestionsResponse suggest(
            @PathVariable @Positive Long villageId,
            @RequestParam(defaultValue = "5") @Min(1) @Max(20) Integer limit,
            @RequestParam(defaultValue = "25.0") @DecimalMin("0.1") @DecimalMax("500.0") Double maxDistanceKm
    ) {
        return suggestionService.suggestNeighbors(villageId, limit, maxDistanceKm);
    }
}
