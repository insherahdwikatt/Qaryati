package com.qaryati.population;

import java.math.BigDecimal;

public record PopulationSummaryResponse(Long governorateId, String nameAr, String nameEn, long villageCount,
        long villagesWithApprovedPopulation, long villagesWithCompetingClaims,
        BigDecimal latestPopulationLow, BigDecimal latestPopulationHigh,
        Integer earliestReferenceYear, Integer latestReferenceYear) {
    static PopulationSummaryResponse from(GovernoratePopulationSummary row) {
        return new PopulationSummaryResponse(row.getGovernorateId(), row.getNameAr(), row.getNameEn(),
                row.getVillageCount(), row.getVillagesWithApprovedPopulation(), row.getVillagesWithCompetingClaims(),
                row.getLatestPopulationLow(), row.getLatestPopulationHigh(),
                row.getEarliestReferenceYear(), row.getLatestReferenceYear());
    }
}
