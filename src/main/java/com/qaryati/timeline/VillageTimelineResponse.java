package com.qaryati.timeline;

import java.time.LocalDate;
import java.util.List;

/**
 * Unified chronological timeline combining explicitly dated approved history entries
 * and effective approved population claims without inventing or interpolating dates.
 */
public record VillageTimelineResponse(
        Long villageId,
        String nameAr,
        String nameEn,
        int totalEvents,
        int datedHistoryCount,
        int populationClaimCount,
        int undatedApprovedHistoryCount,
        String disclaimer,
        List<TimelineEvent> events
) {

    public record TimelineEvent(
            String recordType,
            Long recordId,
            int year,
            LocalDate exactDate,
            String datePrecision,
            String verificationStatus,
            String category,
            String title,
            String description,
            Long populationValue,
            String comparisonContext,
            Integer revision,
            SourceSummary source
    ) {
    }

    public record SourceSummary(
            Long id,
            String title,
            String sourceType,
            LocalDate publicationDate
    ) {
    }
}
