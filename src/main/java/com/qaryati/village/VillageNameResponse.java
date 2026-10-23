package com.qaryati.village;

public record VillageNameResponse(
        Long id,
        Long villageId,
        String name,
        String languageCode,
        String nameType,
        String notes
) {

    public static VillageNameResponse from(VillageName villageName) {
        return new VillageNameResponse(
                villageName.getId(),
                villageName.getVillage().getId(),
                villageName.getName(),
                villageName.getLanguageCode(),
                villageName.getNameType(),
                villageName.getNotes()
        );
    }
}