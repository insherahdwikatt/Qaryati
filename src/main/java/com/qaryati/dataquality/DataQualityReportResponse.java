
package com.qaryati.dataquality;

import java.util.List;

public record DataQualityReportResponse(
        int totalVillages,
        double averageCoverage,
        long fullyCoveredVillages,
        long villagesNeedingAttention,
        List<CategoryGap> categoryGaps,
        List<VillageSummary> villages
) {

    public record CategoryGap(
            String category,
            long missingVillages
    ) {
    }

    public record VillageSummary(
            Long villageId,
            String nameAr,
            String nameEn,
            int coveragePercentage,
            int coveredDimensions,
            List<String> missingDimensions
    ) {
    }
}
