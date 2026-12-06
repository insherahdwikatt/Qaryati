
package com.qaryati.dataquality;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class DataQualityCalculatorTest {

    private final DataQualityCalculator calculator =
            new DataQualityCalculator();

    @Test
    void shouldReturnFullCoverageWhenAllDimensionsAreCovered() {

        var result = calculator.calculate(
                1L, true, 3, 2, 4, 1, 5
        );

        assertEquals(100, result.coveragePercentage());
        assertEquals(6, result.coveredDimensions());
        assertEquals(6, result.totalDimensions());

        assertTrue(result.dimensions().stream()
                .allMatch(VillageDataQualityResponse.Dimension::covered));
    }

    @Test
    void shouldReturnZeroCoverageWhenAllDataIsMissing() {

        var result = calculator.calculate(
                1L, false, 0, 0, 0, 0, 0
        );

        assertEquals(0, result.coveragePercentage());
        assertEquals(0, result.coveredDimensions());
        assertEquals(6, result.totalDimensions());
    }

    @Test
    void shouldCalculatePartialCoverageCorrectly() {

        var result = calculator.calculate(
                1L, true, 2, 1, 0, 4, 0
        );

        assertEquals(67, result.coveragePercentage());
        assertEquals(4, result.coveredDimensions());
    }

    @Test
    void shouldIdentifyMissingDimensions() {

        var result = calculator.calculate(
                1L, true, 2, 1, 0, 4, 0
        );

        var missingDimensions = result.dimensions()
                .stream()
                .filter(dimension -> !dimension.covered())
                .map(VillageDataQualityResponse.Dimension::category)
                .toList();

        assertEquals(2, missingDimensions.size());
        assertTrue(missingDimensions.contains("Heritage"));
        assertTrue(missingDimensions.contains("Facilities"));
    }

    @Test
    void shouldPreserveApprovedRecordCounts() {

        var result = calculator.calculate(
                1L, true, 5, 2, 3, 4, 1
        );

        var population = result.dimensions()
                .stream()
                .filter(d -> d.category().equals("Population"))
                .findFirst()
                .orElseThrow();

        assertEquals(5L, population.approvedRecordCount());
        assertTrue(population.covered());
    }
}
