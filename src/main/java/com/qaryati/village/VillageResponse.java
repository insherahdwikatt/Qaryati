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
    public java.util.Map<String, String> auditValues() {
        var values = new java.util.LinkedHashMap<String, String>();
        values.put("governorateId", governorateId == null ? null : governorateId.toString());
        values.put("nameAr", nameAr);
        values.put("nameEn", nameEn);
        values.put("nameOrigin", nameOrigin);
        values.put("localAffiliation", localAffiliation);
        values.put("locationDescription", locationDescription);
        values.put("latitude", number(latitude));
        values.put("longitude", number(longitude));
        values.put("elevationM", number(elevationM));
        values.put("landAreaKm2", number(landAreaKm2));
        return values;
    }
    private static String number(BigDecimal value) { return value == null ? null : value.stripTrailingZeros().toPlainString(); }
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
