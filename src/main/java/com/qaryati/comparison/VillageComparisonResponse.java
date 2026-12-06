package com.qaryati.comparison;

import com.qaryati.dataquality.VillageDataQualityResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Public API response for side-by-side comparison of 2 to 4 visible villages.
 * Preserves competing approved population claims, reference years, correction revisions,
 * and comparison contexts without silently selecting a canonical population figure.
 */
public record VillageComparisonResponse(
        List<Long> requestedVillageIds,
        List<ComparedVillage> villages,
        ComparisonInsights insights,
        String disclaimer
) {

    public record ComparedVillage(
            Long villageId,
            Long governorateId,
            String governorateNameAr,
            String governorateNameEn,
            String nameAr,
            String nameEn,
            GeographicProfile geography,
            PopulationProfile population,
            HistorySummary history,
            ModuleSummary heritage,
            ModuleSummary economy,
            ModuleSummary facilities,
            VillageDataQualityResponse dataCoverage
    ) {
    }

    public record GeographicProfile(
            boolean hasCoordinates,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal elevationM,
            BigDecimal landAreaKm2,
            String locationDescription
    ) {
    }

    public record PopulationProfile(
            int totalApprovedRecords,
            int effectiveApprovedClaimCount,
            String latestStatus,
            Integer latestReferenceYear,
            Long latestUnambiguousValue,
            Long latestMinValue,
            Long latestMaxValue,
            boolean hasCompetingClaims,
            String note,
            List<PopulationClaimSummary> effectiveClaims
    ) {
    }

    public record PopulationClaimSummary(
            Long recordId,
            long populationValue,
            int referenceYear,
            LocalDate referenceDate,
            String comparisonContext,
            int revision,
            Long sourceId,
            String sourceTitle,
            String sourceType,
            LocalDate sourcePublicationDate
    ) {
    }

    public record HistorySummary(
            int approvedRecordCount,
            List<String> categories,
            Integer earliestEventYear,
            Integer latestEventYear
    ) {
    }

    public record ModuleSummary(
            int approvedRecordCount,
            List<String> categories,
            List<String> highlights
    ) {
    }

    public record ComparisonInsights(
            boolean sameGovernorate,
            List<PairwiseDistance> pairwiseDistances,
            List<PopulationDensityInsight> populationDensities,
            List<PopulationGrowthInsight> populationGrowths,
            SharedCharacteristics sharedCharacteristics,
            CoverageComparison coverageComparison
    ) {
    }

    public record PairwiseDistance(
            Long fromVillageId,
            String fromNameAr,
            Long toVillageId,
            String toNameAr,
            boolean comparable,
            Double distanceKm,
            String note
    ) {
    }

    public record PopulationDensityInsight(
            Long villageId,
            String nameAr,
            boolean comparable,
            boolean boundaryAndPeriodVerified,
            String status,
            Double densityPerKm2,
            Integer referenceYear,
            String comparisonContext,
            String limitation,
            String note
    ) {
    }

    public record PopulationGrowthInsight(
            Long villageId,
            String nameAr,
            boolean comparable,
            String status,
            Integer earliestYear,
            Long earliestPopulation,
            Integer latestYear,
            Long latestPopulation,
            Long absoluteChange,
            Double percentageChange,
            String comparisonContext,
            String note
    ) {
    }

    public record SharedCharacteristics(
            List<String> economicCategories,
            List<String> heritageCategories,
            List<String> facilityCategories,
            List<String> historyCategories
    ) {
    }

    public record CoverageComparison(
            int highestCoveragePercentage,
            int lowestCoveragePercentage,
            int coverageSpreadPercentage,
            List<Long> highestCoverageVillageIds,
            List<Long> lowestCoverageVillageIds,
            List<String> dimensionsCoveredByAll,
            List<String> dimensionsMissingInAll
    ) {
    }
}
