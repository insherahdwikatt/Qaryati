package com.qaryati.village;

public record VillageSuggestionResponse(Long id, Long governorateId, String nameAr, String nameEn,
        String matchedName, boolean alternativeName) {
    static VillageSuggestionResponse from(VillageNameMatch match) {
        return new VillageSuggestionResponse(match.getId(), match.getGovernorateId(), match.getNameAr(),
                match.getNameEn(), match.getMatchedName(), Boolean.TRUE.equals(match.getAlternative()));
    }
}
