package com.qaryati.timeline;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/villages")
@Tag(name = "Timeline", description = "Chronological timeline of explicitly dated approved village evidence")
public class VillageTimelineController {

    private final VillageTimelineService timelineService;

    public VillageTimelineController(VillageTimelineService timelineService) {
        this.timelineService = timelineService;
    }

    @GetMapping("/{villageId}/timeline")
    @Operation(
            summary = "Get chronological village timeline",
            description = "Combines explicitly dated approved history entries and effective approved population "
                    + "claims in chronological order, preserving source references and date precision without "
                    + "inventing dates for undated records."
    )
    public VillageTimelineResponse getTimeline(@PathVariable @Positive Long villageId) {
        return timelineService.getTimeline(villageId);
    }
}
