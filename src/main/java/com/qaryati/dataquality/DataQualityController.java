
package com.qaryati.dataquality;

import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/villages")
public class DataQualityController {

    private final DataQualityService dataQualityService;

    public DataQualityController(
            DataQualityService dataQualityService
    ) {
        this.dataQualityService = dataQualityService;
    }

    @GetMapping("/{villageId}/data-quality")
    public VillageDataQualityResponse getDataQuality(
            @PathVariable @Positive Long villageId
    ) {
        return dataQualityService.analyze(villageId);
    }
}
