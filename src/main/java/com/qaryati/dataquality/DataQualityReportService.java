
package com.qaryati.dataquality;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;

@Service
public class DataQualityReportService {

    private final DataQualityReportRepository repository;
    private final DataQualityCalculator calculator;

    public DataQualityReportService(
            DataQualityReportRepository repository,
            DataQualityCalculator calculator
    ) {
        this.repository = repository;
        this.calculator = calculator;
    }

    @PreAuthorize("hasRole('ADMINISTRATOR')")
    @Transactional(readOnly = true)
    public DataQualityReportResponse generateReport() {

        var rows = repository.findAllCoverage();

        var villages = new ArrayList<
                DataQualityReportResponse.VillageSummary>();

        var gaps = new LinkedHashMap<String, Long>();

        for (String category : new String[]{
                "Geography", "Population", "History",
                "Heritage", "Economy", "Facilities"
        }) {
            gaps.put(category, 0L);
        }

        long totalCovered = 0;
        long totalDimensions = 0;
        long fullyCovered = 0;

        for (var row : rows) {

            var quality = calculator.calculate(
                    row.villageId(),
                    row.hasCoordinates(),
                    row.populationCount(),
                    row.historyCount(),
                    row.heritageCount(),
                    row.economyCount(),
                    row.facilityCount()
            );

            totalCovered += quality.coveredDimensions();
            totalDimensions += quality.totalDimensions();

            if (quality.coveredDimensions()
                    == quality.totalDimensions()) {
                fullyCovered++;
            }

            var missing = quality.dimensions()
                    .stream()
                    .filter(d -> !d.covered())
                    .map(VillageDataQualityResponse.Dimension::category)
                    .toList();

            for (String category : missing) {
                gaps.merge(category, 1L, Long::sum);
            }

            villages.add(
                    new DataQualityReportResponse.VillageSummary(
                            row.villageId(),
                            row.nameAr(),
                            row.nameEn(),
                            quality.coveragePercentage(),
                            quality.coveredDimensions(),
                            missing
                    )
            );
        }

        villages.sort(
                Comparator.comparingInt(
                        DataQualityReportResponse.VillageSummary
                                ::coveredDimensions
                ).thenComparing(
                        DataQualityReportResponse.VillageSummary
                                ::villageId
                )
        );

        var categoryGaps = gaps.entrySet()
                .stream()
                .map(entry ->
                        new DataQualityReportResponse.CategoryGap(
                                entry.getKey(),
                                entry.getValue()
                        )
                )
                .sorted(
                        Comparator.comparingLong(
                                DataQualityReportResponse.CategoryGap
                                        ::missingVillages
                        ).reversed()
                )
                .toList();

        double averageCoverage = totalDimensions == 0
                ? 0.0
                : Math.round(
                        totalCovered * 1000.0 / totalDimensions
                ) / 10.0;

        return new DataQualityReportResponse(
                villages.size(),
                averageCoverage,
                fullyCovered,
                villages.size() - fullyCovered,
                categoryGaps,
                villages
        );
    }
}
