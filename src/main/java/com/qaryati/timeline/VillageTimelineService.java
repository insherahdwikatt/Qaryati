package com.qaryati.timeline;

import com.qaryati.shared.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Assembles a deterministic chronological timeline of explicitly dated approved
 * historical entries and effective approved population evidence.
 */
@Service
public class VillageTimelineService {

    public static final String DISCLAIMER =
            "Timeline includes only workflow-managed approved records carrying explicit dates or years. "
                    + "Undated history entries are excluded rather than assigned estimated dates, and "
                    + "competing population claims for the same year are preserved.";

    private final VillageTimelineRepository repository;

    public VillageTimelineService(VillageTimelineRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public VillageTimelineResponse getTimeline(Long villageId) {
        var village = repository.findVisibleVillage(villageId)
                .orElseThrow(ResourceNotFoundException::new);

        var historyEvents = repository.findDatedApprovedHistory(villageId);
        var populationEvents = repository.findEffectiveApprovedPopulation(villageId);
        int undatedHistory = repository.countUndatedApprovedHistory(villageId);

        List<VillageTimelineResponse.TimelineEvent> combined =
                new ArrayList<>(historyEvents.size() + populationEvents.size());
        combined.addAll(historyEvents);
        combined.addAll(populationEvents);

        combined.sort(Comparator
                .comparingInt(VillageTimelineResponse.TimelineEvent::year)
                .thenComparing(
                        VillageTimelineResponse.TimelineEvent::exactDate,
                        Comparator.nullsFirst(Comparator.naturalOrder()))
                .thenComparing(VillageTimelineResponse.TimelineEvent::recordType)
                .thenComparingLong(VillageTimelineResponse.TimelineEvent::recordId));

        return new VillageTimelineResponse(
                village.id(),
                village.nameAr(),
                village.nameEn(),
                combined.size(),
                historyEvents.size(),
                populationEvents.size(),
                undatedHistory,
                DISCLAIMER,
                List.copyOf(combined)
        );
    }
}
