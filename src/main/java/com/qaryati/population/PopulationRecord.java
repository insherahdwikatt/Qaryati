package com.qaryati.population;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;

@Entity
@Table(name = "population_records")
public class PopulationRecord {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
    @Column(name = "village_id", nullable = false) Long villageId;
    @Column(name = "source_id", nullable = false) Long sourceId;
    @Column(name = "population_value", nullable = false) Long populationValue;
    @Column(name = "reference_year") Integer referenceYear;
    @Column(name = "reference_date") LocalDate referenceDate;
    @Column(columnDefinition = "text") String notes;
    @Column(name = "comparison_context", length = 256) String comparisonContext;
    @Column(name = "citation_details", columnDefinition = "text") String citationDetails;
    @Column(name = "verification_status") String status;
    @Column(name = "created_by") Long createdBy;
    @Column(name = "reviewed_by") Long reviewedBy;
    @Column(name = "reviewed_at") OffsetDateTime reviewedAt;
    @Column(name = "decision_reason", columnDefinition = "text") String decisionReason;
    @Column(name = "created_at", nullable = false) OffsetDateTime createdAt;
    @Column(name = "updated_at", nullable = false) OffsetDateTime updatedAt;
    @Column(name = "workflow_managed", nullable = false) boolean managed;
    @Version Long version;
    int revision;
    @Column(name = "supersedes_id") Long supersedesId;
    protected PopulationRecord() {}
    PopulationRecord(Long villageId, Long actorId, PopulationRequest request) {
        this.villageId = villageId; createdBy = actorId; status = "PENDING"; managed = true;
        createdAt = OffsetDateTime.now(ZoneOffset.UTC); updatedAt = createdAt;
        replace(request);
    }
    void replace(PopulationRequest request) {
        sourceId = request.sourceId(); populationValue = request.populationValue(); referenceYear = request.referenceYear();
        referenceDate = request.referenceDate(); comparisonContext = request.comparisonContext();
        citationDetails = request.citationDetails(); notes = request.notes();
    }
    Map<String, String> auditValues() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("villageId", str(villageId)); values.put("sourceId", str(sourceId));
        values.put("populationValue", str(populationValue)); values.put("referenceYear", str(referenceYear));
        values.put("referenceDate", str(referenceDate)); values.put("comparisonContext", comparisonContext);
        values.put("citationDetails", citationDetails); values.put("status", status); values.put("createdBy", str(createdBy));
        values.put("reviewedBy", str(reviewedBy)); values.put("reviewedAt", str(reviewedAt));
        values.put("decisionReason", decisionReason); values.put("revision", str(revision)); values.put("supersedesId", str(supersedesId));
        values.put("notes", notes == null ? null : "[private notes omitted]");
        // Free-form private methodology notes are not copied into audit snapshots.
        return values;
    }
    static String str(Object value) { return value == null ? null : value.toString(); }
}
