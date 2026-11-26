package com.qaryati.population;

import java.math.BigDecimal;

/**
 * Native-query projection. For each village the most recent reference year with approved,
 * non-superseded evidence is used. Competing approved claims for that year are not resolved:
 * the low/high totals sum each village's minimum and maximum claim respectively.
 */
public interface GovernoratePopulationSummary {
    Long getGovernorateId();
    String getNameAr();
    String getNameEn();
    Long getVillageCount();
    Long getVillagesWithApprovedPopulation();
    Long getVillagesWithCompetingClaims();
    BigDecimal getLatestPopulationLow();
    BigDecimal getLatestPopulationHigh();
    Integer getEarliestReferenceYear();
    Integer getLatestReferenceYear();
}
