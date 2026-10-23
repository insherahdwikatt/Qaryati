package com.qaryati.village;

public record VillageNeighborResponse(
        Long id,
        Long villageId,
        Long neighborVillageId,
        String relationshipDescription
) {

    public static VillageNeighborResponse from(VillageNeighbor neighbor) {
        return new VillageNeighborResponse(
                neighbor.getId(),
                neighbor.getVillage().getId(),
                neighbor.getNeighborVillage().getId(),
                neighbor.getRelationshipDescription()
        );
    }
}