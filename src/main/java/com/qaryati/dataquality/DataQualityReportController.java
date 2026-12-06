
package com.qaryati.dataquality;

import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/data-quality")
public class DataQualityReportController {

    private final DataQualityReportService service;

    public DataQualityReportController(
            DataQualityReportService service
    ) {
        this.service = service;
    }

    @GetMapping("/report")
    public DataQualityReportResponse getReport() {
        return service.generateReport();
    }
}
