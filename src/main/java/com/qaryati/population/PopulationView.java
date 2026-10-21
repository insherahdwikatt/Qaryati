package com.qaryati.population;

import com.qaryati.source.SourceReference;
import java.time.*;

/** Separate public DTO structurally prevents leaking workflow identity or private review notes. */
public sealed interface PopulationView {
    record Public(Long id, Long villageId, Long populationValue, Integer referenceYear, LocalDate referenceDate,
            String comparisonContext, String citationDetails, SourceReference source, String status,
            int revision, Long supersedesId) implements PopulationView {}
    record Internal(Long id, Long villageId, Long populationValue, Integer referenceYear, LocalDate referenceDate,
            String comparisonContext, String citationDetails, SourceReference source, String status,
            int revision, Long supersedesId, Long version, Long createdBy, OffsetDateTime createdAt,
            OffsetDateTime updatedAt, String notes, Long reviewedBy, OffsetDateTime reviewedAt,
            String decisionReason, boolean workflowManaged) implements PopulationView {}
}
