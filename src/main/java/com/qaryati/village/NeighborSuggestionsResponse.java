package com.qaryati.village;

import java.util.List;

/**
 * Read-only coordinate-based nearby village suggestions, explicitly distinguished
 * from officially documented {@code village_neighbors} relationships.
 */
public record NeighborSuggestionsResponse(
        Long villageId,
        String nameAr,
        String nameEn,
        boolean hasTargetCoordinates,
        int limit,
        double maxDistanceKm,
        String suggestionBasis,
        String disclaimer,
        List<SuggestedNeighbor> suggestions
) {

    public record SuggestedNeighbor(
            Long villageId,
            Long governorateId,
            String governorateNameAr,
            String nameAr,
            String nameEn,
            double distanceKm,
            boolean alreadyDocumentedNeighbor,
            String classification
    ) {
    }
}
