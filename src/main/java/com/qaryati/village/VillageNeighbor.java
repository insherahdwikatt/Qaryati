package com.qaryati.village;

import jakarta.persistence.*;

@Entity
@Table(
        name = "village_neighbors",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_village_neighbors_direction",
                columnNames = {"village_id", "neighbor_village_id"}
        )
)
public class VillageNeighbor {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "village_id", nullable = false)
    private Village village;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "neighbor_village_id", nullable = false)
    private Village neighborVillage;

    @Column(name = "relationship_description", columnDefinition = "text")
    private String relationshipDescription;

    protected VillageNeighbor() {
    }

    public VillageNeighbor(
            Village village,
            Village neighborVillage,
            String relationshipDescription
    ) {
        this.village = village;
        this.neighborVillage = neighborVillage;
        this.relationshipDescription = relationshipDescription;
    }

    public Long getId() {
        return id;
    }

    public Village getVillage() {
        return village;
    }

    public Village getNeighborVillage() {
        return neighborVillage;
    }

    public String getRelationshipDescription() {
        return relationshipDescription;
    }

    public void setRelationshipDescription(String relationshipDescription) {
        this.relationshipDescription = relationshipDescription;
    }
}