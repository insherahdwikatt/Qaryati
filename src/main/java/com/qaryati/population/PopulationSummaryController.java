package com.qaryati.population;

import java.util.List;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public, read-only aggregate over approved evidence only. */
@RestController
public class PopulationSummaryController {
    private final PopulationRepository records;

    public PopulationSummaryController(PopulationRepository records) { this.records = records; }

    @GetMapping("/api/v1/population-summaries/governorates")
    @Transactional(readOnly = true)
    public List<PopulationSummaryResponse> byGovernorate() {
        return records.summarizeByGovernorate().stream().map(PopulationSummaryResponse::from).toList();
    }
}
