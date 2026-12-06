package com.qaryati.comparison;

import java.math.BigDecimal;
import java.util.List;

/**
 * Raw read-only snapshot for a single visible village assembled by {@link VillageComparisonRepository}
 * before pure analytics calculation in {@link VillageComparisonCalculator}.
 */
public record VillageComparisonData(
        Long villageId,
        Long governorateId,
        String governorateNameAr,
        String governorateNameEn,
        String nameAr,
        String nameEn,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal elevationM,
        BigDecimal landAreaKm2,
        String locationDescription,
        long totalApprovedPopulationRecords,
        List<VillageComparisonResponse.PopulationClaimSummary> effectivePopulationClaims,
        long approvedHistoryCount,
        List<String> rawHistoryCategories,
        Integer earliestHistoryYear,
        Integer latestHistoryYear,
        long approvedHeritageCount,
        List<String> rawHeritageCategories,
        List<String> heritageHighlights,
        long approvedEconomyCount,
        List<String> rawEconomyCategories,
        List<String> economyHighlights,
        long approvedFacilityCount,
        List<String> rawFacilityCategories,
        List<String> facilityHighlights
) {
}
