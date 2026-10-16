package com.qaryati.village;

import java.math.BigDecimal;

public record VillageResponse(
        Long id,
        Long governorateId,
        String nameAr,
        String nameEn,
        String nameOrigin,
        String localAffiliation,
        String locationDescription,
        BigDecimal latitude,
        BigDecimal longitude,
        BigDecimal elevationM,
        BigDecimal landAreaKm2
) {
    public static VillageResponse from(Village village) {
        return new VillageResponse(
                village.getId(),
                village.getGovernorate() == null ? null : village.getGovernorate().getId(),
                village.getNameAr(),
                village.getNameEn(),
                village.getNameOrigin(),
                village.getLocalAffiliation(),
                village.getLocationDescription(),
                village.getLatitude(),
                village.getLongitude(),
                village.getElevationM(),
                village.getLandAreaKm2()
        );
    }
}
