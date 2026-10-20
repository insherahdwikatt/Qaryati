package com.qaryati.village;

import jakarta.persistence.*;

@Entity
@Table(name = "village_sources", uniqueConstraints = @UniqueConstraint(name = "uq_village_sources_pair", columnNames = {"village_id", "source_id"}))
public class VillageSource {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @Column(name = "village_id", nullable = false) private Long villageId;
    @Column(name = "source_id", nullable = false) private Long sourceId;
    @Column(name = "citation_details", columnDefinition = "text") private String citationDetails;
    protected VillageSource() {}
    VillageSource(Long villageId, Long sourceId, String citationDetails) {
        this.villageId = villageId; this.sourceId = sourceId; this.citationDetails = citationDetails;
    }
    public Long getId() { return id; }
    public Long getVillageId() { return villageId; }
    public Long getSourceId() { return sourceId; }
    public String getCitationDetails() { return citationDetails; }
    void replaceCitation(String citationDetails) { this.citationDetails = citationDetails; }
    java.util.Map<String, String> auditValues() {
        var values = new java.util.LinkedHashMap<String, String>();
        values.put("villageId", villageId.toString());
        values.put("sourceId", sourceId.toString());
        values.put("citationDetails", citationDetails);
        return values;
    }
}
