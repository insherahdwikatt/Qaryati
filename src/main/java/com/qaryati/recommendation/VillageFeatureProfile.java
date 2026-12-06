package com.qaryati.recommendation;

import com.qaryati.shared.CategoryNormalizer;
import com.qaryati.shared.GeoDistance;

import java.math.BigDecimal;
import java.util.Set;

/**
 * Immutable feature snapshot of a publicly visible village built exclusively from
 * approved, workflow-managed evidence and core geographic attributes.
 */
public record VillageFeatureProfile(
        Long villageId,
        Long governorateId,
        String governorateNameAr,
        String governorateNameEn,
        String nameAr,
        String nameEn,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal landAreaKm2,
        BigDecimal elevationM,
        Set<String> economicActivityTypes,
        Set<String> heritageTypes,
        Set<String> historyTypes,
        Set<String> facilityTypes,
        PopulationSnapshot population
) {

    public VillageFeatureProfile {
        economicActivityTypes = CategoryNormalizer.normalizeAll(economicActivityTypes);
        heritageTypes = CategoryNormalizer.normalizeAll(heritageTypes);
        historyTypes = CategoryNormalizer.normalizeAll(historyTypes);
        facilityTypes = CategoryNormalizer.normalizeAll(facilityTypes);
    }

    public boolean hasCoordinates() {
        return GeoDistance.hasCoordinates(latitude, longitude);
    }

    public boolean hasPositiveLandArea() {
        return landAreaKm2 != null && landAreaKm2.compareTo(BigDecimal.ZERO) > 0;
    }

    /**
     * Summary of the village's latest effective (non-superseded) approved population evidence.
     * When competing claims exist for the latest year (differing values or differing comparison
     * contexts), {@code unambiguousValue} is {@code null} and {@code hasCompetingClaims} is {@code true}
     * so no canonical value is silently fabricated.
     */
    public record PopulationSnapshot(
            Integer latestYear,
            Long unambiguousValue,
            boolean hasCompetingClaims,
            int claimCount,
            String comparisonContext
    ) {
        public boolean hasUnambiguousValue() {
            return latestYear != null && !hasCompetingClaims && unambiguousValue != null;
        }
    }
}
