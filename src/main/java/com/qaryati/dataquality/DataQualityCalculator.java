
package com.qaryati.dataquality;

import org.springframework.stereotype.Component;
import java.util.List;

@Component
public class DataQualityCalculator {

    public VillageDataQualityResponse calculate(
            Long villageId,
            boolean hasCoordinates,
            long populationCount,
            long historyCount,
            long heritageCount,
            long economyCount,
            long facilityCount
    ) {

        List<VillageDataQualityResponse.Dimension> dimensions = List.of(

                new VillageDataQualityResponse.Dimension(
                        "Geography",
                        hasCoordinates,
                        null,
                        hasCoordinates
                                ? "Geographic coordinates available"
                                : "Geographic coordinates missing"
                ),

                createDimension("Population", populationCount),
                createDimension("History", historyCount),
                createDimension("Heritage", heritageCount),
                createDimension("Economy", economyCount),
                createDimension("Facilities", facilityCount)
        );

        int totalDimensions = dimensions.size();

        int coveredDimensions = (int) dimensions.stream()
                .filter(VillageDataQualityResponse.Dimension::covered)
                .count();

        int coveragePercentage = (int) Math.round(
                coveredDimensions * 100.0 / totalDimensions
        );

        return new VillageDataQualityResponse(
                villageId,
                coveragePercentage,
                coveredDimensions,
                totalDimensions,
                dimensions
        );
    }

    private VillageDataQualityResponse.Dimension createDimension(
            String category,
            long approvedCount
    ) {

        boolean covered = approvedCount > 0;

        return new VillageDataQualityResponse.Dimension(
                category,
                covered,
                approvedCount,
                covered
                        ? "Approved evidence available"
                        : "No approved evidence available"
        );
    }
}
