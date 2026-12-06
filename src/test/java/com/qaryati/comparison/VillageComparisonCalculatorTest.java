package com.qaryati.comparison;

import com.qaryati.dataquality.DataQualityCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VillageComparisonCalculatorTest {

    private final VillageComparisonCalculator calculator =
            new VillageComparisonCalculator(new DataQualityCalculator());

    private VillageComparisonResponse.PopulationClaimSummary claim(
            long id, long value, int year, String context, int revision, long sourceId, String sourceTitle
    ) {
        return new VillageComparisonResponse.PopulationClaimSummary(
                id, value, year, null, context, revision, sourceId, sourceTitle, "report", LocalDate.of(2020, 1, 1)
        );
    }

    @Test
    void computesValidComparisonWithDensityGrowthDistanceAndSharedCategories() {
        var v1 = new VillageComparisonData(
                1L, 10L, "بيت لحم", "Bethlehem", "بتير", "Battir",
                new BigDecimal("31.7195"), new BigDecimal("35.1410"),
                new BigDecimal("761"), new BigDecimal("8.0"), "شمال غرب بيت لحم",
                2L,
                List.of(
                        claim(101L, 4000L, 2007, "PCBS locality", 0, 1L, "PCBS 2007"),
                        claim(102L, 4600L, 2017, "PCBS locality", 0, 2L, "PCBS 2017")
                ),
                1L, List.of("Cultural history"), 2014, 2014,
                2L, List.of("Archaeological site", "water_system"), List.of("المدرجات"),
                1L, List.of("Agriculture"), List.of("زراعة الزيتون"),
                1L, List.of("school"), List.of("مدرسة بتير")
        );

        var v2 = new VillageComparisonData(
                2L, 10L, "بيت لحم", "Bethlehem", "حوسان", "Husan",
                new BigDecimal("31.7100"), new BigDecimal("35.1340"),
                new BigDecimal("804"), new BigDecimal("10.0"), "غرب بيت لحم",
                1L,
                List.of(claim(201L, 7000L, 2017, "PCBS locality", 0, 2L, "PCBS 2017")),
                1L, List.of("cultural_history"), 2010, 2010,
                1L, List.of("ARCHAEOLOGICAL_SITE"), List.of("خربة"),
                1L, List.of("agriculture"), List.of("الزراعة"),
                1L, List.of("SCHOOL"), List.of("مدرسة حوسان")
        );

        var result = calculator.compare(List.of(v1, v2));

        assertEquals(List.of(1L, 2L), result.requestedVillageIds());
        assertEquals(2, result.villages().size());
        assertTrue(result.insights().sameGovernorate());

        // Pairwise distance
        assertEquals(1, result.insights().pairwiseDistances().size());
        var dist = result.insights().pairwiseDistances().get(0);
        assertTrue(dist.comparable());
        assertNotNull(dist.distanceKm());
        assertTrue(dist.distanceKm() > 0.5 && dist.distanceKm() < 2.0);

        // Indicative density (unverified boundary/time-period alignment under schema V1-V8)
        var d1 = result.insights().populationDensities().get(0);
        assertFalse(d1.comparable());
        assertFalse(d1.boundaryAndPeriodVerified());
        assertEquals("INDICATIVE_UNVERIFIED_ALIGNMENT", d1.status());
        assertEquals(575.0, d1.densityPerKm2()); // 4600 / 8.0
        assertEquals(2017, d1.referenceYear());
        assertNotNull(d1.limitation());
        assertTrue(d1.limitation().contains("reference year"));
        assertTrue(d1.note().contains("Indicative ratio"));

        // Growth
        var g1 = result.insights().populationGrowths().get(0);
        assertTrue(g1.comparable());
        assertEquals("AVAILABLE", g1.status());
        assertEquals(600L, g1.absoluteChange());
        assertEquals(15.0, g1.percentageChange()); // +600 / 4000 = +15.0%

        var g2 = result.insights().populationGrowths().get(1);
        assertFalse(g2.comparable());
        assertEquals("INSUFFICIENT_HISTORY", g2.status());

        // Normalized shared categories
        assertEquals(List.of("agriculture"), result.insights().sharedCharacteristics().economicCategories());
        assertEquals(List.of("archaeological_site"), result.insights().sharedCharacteristics().heritageCategories());
        assertEquals(List.of("school"), result.insights().sharedCharacteristics().facilityCategories());
        assertEquals(List.of("cultural_history"), result.insights().sharedCharacteristics().historyCategories());

        // Data coverage parity (both 100%)
        assertEquals(100, result.insights().coverageComparison().highestCoveragePercentage());
        assertEquals(0, result.insights().coverageComparison().coverageSpreadPercentage());
        assertEquals(6, result.insights().coverageComparison().dimensionsCoveredByAll().size());
    }

    @Test
    void preservesCompetingPopulationClaimsWithoutChoosingCanonicalValue() {
        var withConflict = new VillageComparisonData(
                1L, 10L, "بيت لحم", "Bethlehem", "أرطاس", "Artas",
                null, null, null, new BigDecimal("5.0"), null,
                2L,
                List.of(
                        claim(1L, 5000L, 2017, "PCBS locality", 0, 1L, "Source A"),
                        claim(2L, 5400L, 2017, "PCBS locality", 0, 2L, "Source B")
                ),
                0L, List.of(), null, null,
                0L, List.of(), List.of(),
                0L, List.of(), List.of(),
                0L, List.of(), List.of()
        );
        var minimal = new VillageComparisonData(
                2L, null, null, null, "قرية", null,
                null, null, null, null, null,
                0L, List.of(),
                0L, List.of(), null, null,
                0L, List.of(), List.of(),
                0L, List.of(), List.of(),
                0L, List.of(), List.of()
        );

        var result = calculator.compare(List.of(withConflict, minimal));

        var pop = result.villages().get(0).population();
        assertEquals("COMPETING_CLAIMS", pop.latestStatus());
        assertNull(pop.latestUnambiguousValue());
        assertEquals(5000L, pop.latestMinValue());
        assertEquals(5400L, pop.latestMaxValue());
        assertTrue(pop.hasCompetingClaims());
        assertEquals(2, pop.effectiveClaims().size());

        var density = result.insights().populationDensities().get(0);
        assertFalse(density.comparable());
        assertFalse(density.boundaryAndPeriodVerified());
        assertEquals("COMPETING_POPULATION_CLAIMS", density.status());
        assertNull(density.densityPerKm2());
        assertNull(density.limitation());

        var dist = result.insights().pairwiseDistances().get(0);
        assertFalse(dist.comparable());
        assertNull(dist.distanceKm());

        assertFalse(result.insights().sameGovernorate());
        assertTrue(result.insights().sharedCharacteristics().economicCategories().isEmpty());
    }

    @Test
    void marksDifferentComparisonContextsAndZeroBaselineAsIncomparableForGrowth() {
        var differentContexts = new VillageComparisonData(
                1L, 10L, "نابلس", "Nablus", "سبسطية", "Sebastia",
                null, null, null, null, null,
                2L,
                List.of(
                        claim(1L, 2600L, 2007, "ARIJ village boundary", 0, 1L, "ARIJ"),
                        claim(2L, 3200L, 2017, "PCBS locality boundary", 0, 2L, "PCBS")
                ),
                0L, List.of(), null, null,
                0L, List.of(), List.of(),
                0L, List.of(), List.of(),
                0L, List.of(), List.of()
        );
        var zeroBaseline = new VillageComparisonData(
                2L, 10L, "نابلس", "Nablus", "قرية تاريخية", "Historic Village",
                null, null, null, null, null,
                2L,
                List.of(
                        claim(3L, 0L, 1967, "Census locality", 0, 1L, "Source 1"),
                        claim(4L, 500L, 2017, "Census locality", 0, 2L, "Source 2")
                ),
                0L, List.of(), null, null,
                0L, List.of(), List.of(),
                0L, List.of(), List.of(),
                0L, List.of(), List.of()
        );

        var result = calculator.compare(List.of(differentContexts, zeroBaseline));

        var g1 = result.insights().populationGrowths().get(0);
        assertFalse(g1.comparable());
        assertEquals("INCOMPARABLE_CONTEXTS", g1.status());
        assertNull(g1.percentageChange());

        var g2 = result.insights().populationGrowths().get(1);
        assertFalse(g2.comparable());
        assertEquals("ZERO_BASELINE", g2.status());
        assertEquals(500L, g2.absoluteChange());
        assertNull(g2.percentageChange());
    }
}
