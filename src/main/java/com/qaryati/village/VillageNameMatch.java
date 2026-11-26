package com.qaryati.village;

/** Native-query projection: one village plus the best primary or alternative name that matched. */
public interface VillageNameMatch {
    Long getId();
    Long getGovernorateId();
    String getNameAr();
    String getNameEn();
    String getMatchedName();
    /** True when the match came from village_names rather than the village's own names. */
    Boolean getAlternative();
}
