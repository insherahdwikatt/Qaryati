package com.qaryati.village;

import com.qaryati.shared.GeoDistance;
import com.qaryati.shared.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * Generates read-only geographic neighbor suggestions based on Haversine coordinate distance.
 * Clearly distinguishes automated proximity suggestions from officially documented
 * {@code village_neighbors} records and never mutates neighbor relationships.
 */
@Service
public class NeighborSuggestionService {

    public static final String BASIS = "HAVERSINE_COORDINATE_DISTANCE";
    public static final String DISCLAIMER =
            "These nearby villages are generated automatically from geographic coordinates and are "
                    + "distinct from officially documented neighbor relationships. No neighbor records "
                    + "are created or modified automatically.";

    private final NeighborSuggestionRepository repository;

    public NeighborSuggestionService(NeighborSuggestionRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public NeighborSuggestionsResponse suggestNeighbors(
            Long villageId,
            int limit,
            double maxDistanceKm
    ) {
        var allVisible = repository.findAllVisibleVillageCoordinates();
        var target = allVisible.stream()
                .filter(v -> villageId.equals(v.id()))
                .findFirst()
                .orElseThrow(ResourceNotFoundException::new);

        boolean hasCoords = GeoDistance.hasCoordinates(target.latitude(), target.longitude());
        if (!hasCoords) {
            return new NeighborSuggestionsResponse(
                    target.id(),
                    target.nameAr(),
                    target.nameEn(),
                    false,
                    limit,
                    maxDistanceKm,
                    BASIS,
                    "Geographic coordinates are missing for this village; automated proximity suggestions cannot be calculated.",
                    List.of()
            );
        }

        Set<Long> documentedIds = repository.findDocumentedNeighborIds(villageId);
        List<NeighborSuggestionsResponse.SuggestedNeighbor> candidates = new ArrayList<>();

        for (var other : allVisible) {
            if (villageId.equals(other.id())) {
                continue;
            }
            Double dist = GeoDistance.haversineKm(
                    target.latitude(), target.longitude(),
                    other.latitude(), other.longitude()
            );
            if (dist == null || dist > maxDistanceKm) {
                continue;
            }
            boolean documented = documentedIds.contains(other.id());
            candidates.add(new NeighborSuggestionsResponse.SuggestedNeighbor(
                    other.id(),
                    other.governorateId(),
                    other.governorateNameAr(),
                    other.nameAr(),
                    other.nameEn(),
                    GeoDistance.round(dist, 2),
                    documented,
                    documented ? "DOCUMENTED_NEIGHBOR" : "GEOGRAPHIC_SUGGESTION"
            ));
        }

        candidates.sort(Comparator
                .comparingDouble(NeighborSuggestionsResponse.SuggestedNeighbor::distanceKm)
                .thenComparingLong(NeighborSuggestionsResponse.SuggestedNeighbor::villageId));

        List<NeighborSuggestionsResponse.SuggestedNeighbor> top = candidates.size() > limit
                ? List.copyOf(candidates.subList(0, limit))
                : List.copyOf(candidates);

        return new NeighborSuggestionsResponse(
                target.id(),
                target.nameAr(),
                target.nameEn(),
                true,
                limit,
                maxDistanceKm,
                BASIS,
                DISCLAIMER,
                top
        );
    }
}
