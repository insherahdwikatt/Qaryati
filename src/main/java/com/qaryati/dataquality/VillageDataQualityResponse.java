
package com.qaryati.dataquality;

import java.util.List;

public record VillageDataQualityResponse(
        Long villageId,
        int coveragePercentage,
        int coveredDimensions,
        int totalDimensions,
        List<Dimension> dimensions
) {

    public record Dimension(
            String category,
            boolean covered,
            Long approvedRecordCount,
            String explanation
    ) {
    }
}
