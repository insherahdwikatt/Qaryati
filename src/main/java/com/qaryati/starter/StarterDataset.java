package com.qaryati.starter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Offline curated content. No account, actor, approval, timestamp or database ID fields. */
public record StarterDataset(String datasetKey, LocalDate curatedOn, List<Governorate> governorates,
        List<Source> sources, List<Village> villages, List<Population> populations,
        List<Heritage> heritage, List<String> gaps) {
    public record Governorate(String key, String nameAr, String nameEn, List<String> aliases) {}
    public record Source(String key, String title, String organization, String url, LocalDate publicationDate,
            Integer publicationYear, LocalDate accessedOn, String section, String retrievalNote) {
        String citation() {
            return section + "; accessed " + accessedOn + (publicationYear == null ? "" : "; publication year " + publicationYear + " (day unknown)")
                    + (retrievalNote == null ? "" : "; " + retrievalNote);
        }
    }
    public record Evidence(String source, String section, List<String> fields) {}
    public record Village(String key, String nameAr, String nameEn, List<String> aliases, String governorate,
            String locationDescription, BigDecimal latitude, BigDecimal longitude, BigDecimal elevationM,
            BigDecimal landAreaKm2, String nameOrigin, String localAffiliation, List<Evidence> evidence) {}
    public record Population(String key, String village, String source, Long populationValue, Integer referenceYear,
            String comparisonContext, String section, String notes) {}
    public record Heritage(String key, String village, String source, String name, String itemType,
            String description, String section, BigDecimal latitude, BigDecimal longitude) {}
}
