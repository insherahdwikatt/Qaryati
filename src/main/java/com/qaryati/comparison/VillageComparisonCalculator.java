package com.qaryati.comparison;

import com.qaryati.dataquality.DataQualityCalculator;
import com.qaryati.dataquality.VillageDataQualityResponse;
import com.qaryati.shared.CategoryNormalizer;
import com.qaryati.shared.GeoDistance;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

/**
 * Pure, persistence-free comparison engine for 2 to 4 villages.
 * Respects ADR-005 population semantics (never silently resolving competing claims or
 * combining incompatible comparison contexts) and reuses {@link DataQualityCalculator}
 * for exact coverage consistency.
 */
@Component
public class VillageComparisonCalculator {

    public static final String DISCLAIMER =
            "Comparison uses only workflow-managed approved evidence and core village attributes. "
                    + "Competing population claims are preserved without selecting a canonical value, "
                    + "derived metrics are computed only when underlying evidence is comparable, and "
                    + "indicative population density ratios do not verify geographic boundary or time-period "
                    + "alignment between documented land area and dated population claims.";

    public static final String DENSITY_ALIGNMENT_LIMITATION =
            "Documented land_area_km2 does not store a reference year or geographic boundary definition; "
                    + "boundary and time-period alignment with the population claim cannot be verified.";

    private final DataQualityCalculator dataQualityCalculator;

    public VillageComparisonCalculator(DataQualityCalculator dataQualityCalculator) {
        this.dataQualityCalculator = dataQualityCalculator;
    }

    public VillageComparisonResponse compare(List<VillageComparisonData> orderedVillages) {
        List<Long> requestedIds = orderedVillages.stream()
                .map(VillageComparisonData::villageId)
                .toList();

        List<VillageComparisonResponse.ComparedVillage> compared = new ArrayList<>(orderedVillages.size());
        List<VillageComparisonResponse.PopulationDensityInsight> densities = new ArrayList<>(orderedVillages.size());
        List<VillageComparisonResponse.PopulationGrowthInsight> growths = new ArrayList<>(orderedVillages.size());

        for (VillageComparisonData raw : orderedVillages) {
            boolean hasCoords = GeoDistance.hasCoordinates(raw.latitude(), raw.longitude());

            var geography = new VillageComparisonResponse.GeographicProfile(
                    hasCoords,
                    raw.latitude(),
                    raw.longitude(),
                    raw.elevationM(),
                    raw.landAreaKm2(),
                    raw.locationDescription()
            );

            var populationProfile = buildPopulationProfile(
                    raw.totalApprovedPopulationRecords(),
                    raw.effectivePopulationClaims()
            );

            List<String> historyCats = List.copyOf(CategoryNormalizer.normalizeAll(raw.rawHistoryCategories()));
            List<String> heritageCats = List.copyOf(CategoryNormalizer.normalizeAll(raw.rawHeritageCategories()));
            List<String> economyCats = List.copyOf(CategoryNormalizer.normalizeAll(raw.rawEconomyCategories()));
            List<String> facilityCats = List.copyOf(CategoryNormalizer.normalizeAll(raw.rawFacilityCategories()));

            var historySummary = new VillageComparisonResponse.HistorySummary(
                    (int) raw.approvedHistoryCount(),
                    historyCats,
                    raw.earliestHistoryYear(),
                    raw.latestHistoryYear()
            );
            var heritageSummary = new VillageComparisonResponse.ModuleSummary(
                    (int) raw.approvedHeritageCount(),
                    heritageCats,
                    raw.heritageHighlights() == null ? List.of() : List.copyOf(raw.heritageHighlights())
            );
            var economySummary = new VillageComparisonResponse.ModuleSummary(
                    (int) raw.approvedEconomyCount(),
                    economyCats,
                    raw.economyHighlights() == null ? List.of() : List.copyOf(raw.economyHighlights())
            );
            var facilitySummary = new VillageComparisonResponse.ModuleSummary(
                    (int) raw.approvedFacilityCount(),
                    facilityCats,
                    raw.facilityHighlights() == null ? List.of() : List.copyOf(raw.facilityHighlights())
            );

            VillageDataQualityResponse dataCoverage = dataQualityCalculator.calculate(
                    raw.villageId(),
                    hasCoords,
                    raw.totalApprovedPopulationRecords(),
                    raw.approvedHistoryCount(),
                    raw.approvedHeritageCount(),
                    raw.approvedEconomyCount(),
                    raw.approvedFacilityCount()
            );

            compared.add(new VillageComparisonResponse.ComparedVillage(
                    raw.villageId(),
                    raw.governorateId(),
                    raw.governorateNameAr(),
                    raw.governorateNameEn(),
                    raw.nameAr(),
                    raw.nameEn(),
                    geography,
                    populationProfile,
                    historySummary,
                    heritageSummary,
                    economySummary,
                    facilitySummary,
                    dataCoverage
            ));

            densities.add(computeDensity(raw, populationProfile));
            growths.add(computeGrowth(raw, populationProfile));
        }

        boolean sameGovernorate = computeSameGovernorate(orderedVillages);
        List<VillageComparisonResponse.PairwiseDistance> distances = computePairwiseDistances(orderedVillages);
        var shared = new VillageComparisonResponse.SharedCharacteristics(
                intersectCategories(compared.stream().map(v -> v.economy().categories()).toList()),
                intersectCategories(compared.stream().map(v -> v.heritage().categories()).toList()),
                intersectCategories(compared.stream().map(v -> v.facilities().categories()).toList()),
                intersectCategories(compared.stream().map(v -> v.history().categories()).toList())
        );
        var coverageComparison = computeCoverageComparison(compared);

        var insights = new VillageComparisonResponse.ComparisonInsights(
                sameGovernorate,
                distances,
                List.copyOf(densities),
                List.copyOf(growths),
                shared,
                coverageComparison
        );

        return new VillageComparisonResponse(
                requestedIds,
                List.copyOf(compared),
                insights,
                DISCLAIMER
        );
    }

    private VillageComparisonResponse.PopulationProfile buildPopulationProfile(
            long totalApprovedRecords,
            List<VillageComparisonResponse.PopulationClaimSummary> effectiveClaimsInput
    ) {
        List<VillageComparisonResponse.PopulationClaimSummary> claims = effectiveClaimsInput == null
                ? List.of()
                : effectiveClaimsInput.stream()
                        .sorted(Comparator
                                .comparingInt(VillageComparisonResponse.PopulationClaimSummary::referenceYear)
                                .thenComparing(
                                        VillageComparisonResponse.PopulationClaimSummary::referenceDate,
                                        Comparator.nullsFirst(Comparator.naturalOrder()))
                                .thenComparingLong(VillageComparisonResponse.PopulationClaimSummary::recordId))
                        .toList();

        if (claims.isEmpty()) {
            return new VillageComparisonResponse.PopulationProfile(
                    (int) totalApprovedRecords,
                    0,
                    "MISSING",
                    null,
                    null,
                    null,
                    null,
                    false,
                    "No approved workflow-managed population evidence is available.",
                    List.of()
            );
        }

        Map<Integer, List<VillageComparisonResponse.PopulationClaimSummary>> byYear = claims.stream()
                .collect(Collectors.groupingBy(
                        VillageComparisonResponse.PopulationClaimSummary::referenceYear,
                        TreeMap::new,
                        Collectors.toList()
                ));

        boolean anyYearCompeting = byYear.values().stream().anyMatch(this::hasCompetition);

        int latestYear = byYear.keySet().stream().mapToInt(Integer::intValue).max().orElseThrow();
        List<VillageComparisonResponse.PopulationClaimSummary> latestClaims = byYear.get(latestYear);

        long minVal = latestClaims.stream().mapToLong(VillageComparisonResponse.PopulationClaimSummary::populationValue).min().orElseThrow();
        long maxVal = latestClaims.stream().mapToLong(VillageComparisonResponse.PopulationClaimSummary::populationValue).max().orElseThrow();

        boolean latestCompeting = hasCompetition(latestClaims);
        if (latestCompeting) {
            return new VillageComparisonResponse.PopulationProfile(
                    (int) totalApprovedRecords,
                    claims.size(),
                    "COMPETING_CLAIMS",
                    latestYear,
                    null,
                    minVal,
                    maxVal,
                    true,
                    String.format(
                            Locale.ROOT,
                            "Multiple competing approved claims exist for %d (range %,d to %,d); no single canonical value is selected.",
                            latestYear, minVal, maxVal
                    ),
                    claims
            );
        }

        String note = anyYearCompeting
                ? String.format(
                        Locale.ROOT,
                        "Latest approved population evidence (%d) is unambiguous; competing claims exist in an earlier year.",
                        latestYear
                )
                : String.format(
                        Locale.ROOT,
                        "Unambiguous approved population evidence available for %d.",
                        latestYear
                );

        return new VillageComparisonResponse.PopulationProfile(
                (int) totalApprovedRecords,
                claims.size(),
                "SINGLE_CLAIM",
                latestYear,
                minVal,
                minVal,
                maxVal,
                anyYearCompeting,
                note,
                claims
        );
    }

    private boolean hasCompetition(List<VillageComparisonResponse.PopulationClaimSummary> yearClaims) {
        long distinctValues = yearClaims.stream()
                .mapToLong(VillageComparisonResponse.PopulationClaimSummary::populationValue)
                .distinct()
                .count();
        long distinctContexts = yearClaims.stream()
                .map(VillageComparisonResponse.PopulationClaimSummary::comparisonContext)
                .filter(Objects::nonNull)
                .distinct()
                .count();
        return distinctValues > 1 || distinctContexts > 1;
    }

    private VillageComparisonResponse.PopulationDensityInsight computeDensity(
            VillageComparisonData raw,
            VillageComparisonResponse.PopulationProfile population
    ) {
        if ("MISSING".equals(population.latestStatus())) {
            return new VillageComparisonResponse.PopulationDensityInsight(
                    raw.villageId(), raw.nameAr(), false, false, "MISSING_POPULATION",
                    null, null, null, null,
                    "Approved population evidence is missing."
            );
        }
        if ("COMPETING_CLAIMS".equals(population.latestStatus()) || population.latestUnambiguousValue() == null) {
            return new VillageComparisonResponse.PopulationDensityInsight(
                    raw.villageId(), raw.nameAr(), false, false, "COMPETING_POPULATION_CLAIMS",
                    null, population.latestReferenceYear(), null, null,
                    "Competing approved population claims exist for the latest year; no canonical figure is chosen to compute density."
            );
        }
        if (raw.landAreaKm2() == null || raw.landAreaKm2().compareTo(BigDecimal.ZERO) <= 0) {
            return new VillageComparisonResponse.PopulationDensityInsight(
                    raw.villageId(), raw.nameAr(), false, false, "MISSING_LAND_AREA",
                    null, population.latestReferenceYear(), null, null,
                    "Documented land area is missing; population density cannot be calculated."
            );
        }

        String context = population.effectiveClaims().stream()
                .filter(c -> c.referenceYear() == population.latestReferenceYear())
                .map(VillageComparisonResponse.PopulationClaimSummary::comparisonContext)
                .findFirst()
                .orElse(null);

        double density = GeoDistance.round(
                population.latestUnambiguousValue() / raw.landAreaKm2().doubleValue(),
                1
        );

        // Schema V1 stores villages.land_area_km2 without a reference year or boundary definition,
        // so strict boundary/time-period comparability with the dated population claim cannot be established.
        return new VillageComparisonResponse.PopulationDensityInsight(
                raw.villageId(),
                raw.nameAr(),
                false,
                false,
                "INDICATIVE_UNVERIFIED_ALIGNMENT",
                density,
                population.latestReferenceYear(),
                context,
                DENSITY_ALIGNMENT_LIMITATION,
                String.format(
                        Locale.ROOT,
                        "Indicative ratio only: %d approved population (%,d) divided by %.2f km² documented land area. "
                                + "Geographic boundary and time-period compatibility is unverified.",
                        population.latestReferenceYear(),
                        population.latestUnambiguousValue(),
                        raw.landAreaKm2().doubleValue()
                )
        );
    }

    private VillageComparisonResponse.PopulationGrowthInsight computeGrowth(
            VillageComparisonData raw,
            VillageComparisonResponse.PopulationProfile population
    ) {
        List<VillageComparisonResponse.PopulationClaimSummary> claims = population.effectiveClaims();
        long distinctYearsOverall = claims.stream()
                .mapToInt(VillageComparisonResponse.PopulationClaimSummary::referenceYear)
                .distinct()
                .count();

        if (distinctYearsOverall < 2) {
            return new VillageComparisonResponse.PopulationGrowthInsight(
                    raw.villageId(), raw.nameAr(), false, "INSUFFICIENT_HISTORY",
                    null, null, null, null, null, null, null,
                    "At least two distinct approved reference years are required to compute population growth."
            );
        }

        Map<String, List<VillageComparisonResponse.PopulationClaimSummary>> byContext = new LinkedHashMap<>();
        for (var claim : claims) {
            if (claim.comparisonContext() != null && !claim.comparisonContext().isBlank()) {
                byContext.computeIfAbsent(claim.comparisonContext(), k -> new ArrayList<>()).add(claim);
            }
        }

        record ComparableSeries(
                String context,
                int earliestYear,
                long earliestPop,
                int latestYear,
                long latestPop
        ) {}

        List<ComparableSeries> validSeries = new ArrayList<>();
        boolean sawCompetingWithinSeries = false;

        for (var entry : byContext.entrySet()) {
            Map<Integer, List<VillageComparisonResponse.PopulationClaimSummary>> years = entry.getValue().stream()
                    .collect(Collectors.groupingBy(
                            VillageComparisonResponse.PopulationClaimSummary::referenceYear,
                            TreeMap::new,
                            Collectors.toList()
                    ));
            if (years.size() < 2) {
                continue;
            }
            boolean hasConflictInContext = years.values().stream()
                    .anyMatch(list -> list.stream()
                            .mapToLong(VillageComparisonResponse.PopulationClaimSummary::populationValue)
                            .distinct()
                            .count() > 1);
            if (hasConflictInContext) {
                sawCompetingWithinSeries = true;
                continue;
            }
            int firstYear = years.keySet().iterator().next();
            int lastYear = ((TreeMap<Integer, List<VillageComparisonResponse.PopulationClaimSummary>>) years).lastKey();
            long firstPop = years.get(firstYear).get(0).populationValue();
            long lastPop = years.get(lastYear).get(0).populationValue();
            validSeries.add(new ComparableSeries(entry.getKey(), firstYear, firstPop, lastYear, lastPop));
        }

        if (validSeries.isEmpty()) {
            if (sawCompetingWithinSeries) {
                return new VillageComparisonResponse.PopulationGrowthInsight(
                        raw.villageId(), raw.nameAr(), false, "COMPETING_CLAIMS",
                        null, null, null, null, null, null, null,
                        "Competing approved population counts within the same comparison context prevent unambiguous growth calculation."
                );
            }
            return new VillageComparisonResponse.PopulationGrowthInsight(
                    raw.villageId(), raw.nameAr(), false, "INCOMPARABLE_CONTEXTS",
                    null, null, null, null, null, null, null,
                    "Approved population records span multiple years, but their comparison contexts differ and cannot be directly combined."
            );
        }

        if (validSeries.size() > 1) {
            return new VillageComparisonResponse.PopulationGrowthInsight(
                    raw.villageId(), raw.nameAr(), false, "INCOMPARABLE_CONTEXTS",
                    null, null, null, null, null, null, null,
                    "Multiple distinct comparison contexts span multiple years; no single canonical growth series is selected."
            );
        }

        ComparableSeries series = validSeries.get(0);
        if (series.earliestPop() == 0L) {
            return new VillageComparisonResponse.PopulationGrowthInsight(
                    raw.villageId(), raw.nameAr(), false, "ZERO_BASELINE",
                    series.earliestYear(), series.earliestPop(), series.latestYear(), series.latestPop(),
                    series.latestPop() - series.earliestPop(), null, series.context(),
                    "Baseline population count is zero; percentage growth is undefined."
            );
        }

        long absoluteChange = series.latestPop() - series.earliestPop();
        double percentageChange = GeoDistance.round(
                (absoluteChange * 100.0) / series.earliestPop(),
                1
        );

        return new VillageComparisonResponse.PopulationGrowthInsight(
                raw.villageId(),
                raw.nameAr(),
                true,
                "AVAILABLE",
                series.earliestYear(),
                series.earliestPop(),
                series.latestYear(),
                series.latestPop(),
                absoluteChange,
                percentageChange,
                series.context(),
                String.format(
                        Locale.ROOT,
                        "Computed between %d and %d within identical comparison context.",
                        series.earliestYear(),
                        series.latestYear()
                )
        );
    }

    private boolean computeSameGovernorate(List<VillageComparisonData> villages) {
        if (villages.isEmpty() || villages.get(0).governorateId() == null) {
            return false;
        }
        Long firstGov = villages.get(0).governorateId();
        return villages.stream().allMatch(v -> firstGov.equals(v.governorateId()));
    }

    private List<VillageComparisonResponse.PairwiseDistance> computePairwiseDistances(
            List<VillageComparisonData> villages
    ) {
        List<VillageComparisonResponse.PairwiseDistance> pairs = new ArrayList<>();
        for (int i = 0; i < villages.size(); i++) {
            for (int j = i + 1; j < villages.size(); j++) {
                var a = villages.get(i);
                var b = villages.get(j);
                Double dist = GeoDistance.haversineKm(
                        a.latitude(), a.longitude(), b.latitude(), b.longitude()
                );
                if (dist == null) {
                    pairs.add(new VillageComparisonResponse.PairwiseDistance(
                            a.villageId(), a.nameAr(), b.villageId(), b.nameAr(),
                            false, null,
                            "Geographic coordinates are missing for one or both villages."
                    ));
                } else {
                    double rounded = GeoDistance.round(dist, 2);
                    pairs.add(new VillageComparisonResponse.PairwiseDistance(
                            a.villageId(), a.nameAr(), b.villageId(), b.nameAr(),
                            true, rounded,
                            String.format(Locale.ROOT, "Great-circle Haversine distance is %.2f km.", rounded)
                    ));
                }
            }
        }
        return List.copyOf(pairs);
    }

    private List<String> intersectCategories(List<List<String>> perVillageCategories) {
        if (perVillageCategories.isEmpty()) {
            return List.of();
        }
        for (List<String> list : perVillageCategories) {
            if (list == null || list.isEmpty()) {
                return List.of();
            }
        }
        Set<String> common = new TreeSet<>(perVillageCategories.get(0));
        for (int i = 1; i < perVillageCategories.size(); i++) {
            common.retainAll(perVillageCategories.get(i));
        }
        return List.copyOf(common);
    }

    private VillageComparisonResponse.CoverageComparison computeCoverageComparison(
            List<VillageComparisonResponse.ComparedVillage> compared
    ) {
        int highest = compared.stream()
                .mapToInt(v -> v.dataCoverage().coveragePercentage())
                .max().orElse(0);
        int lowest = compared.stream()
                .mapToInt(v -> v.dataCoverage().coveragePercentage())
                .min().orElse(0);

        List<Long> highestIds = compared.stream()
                .filter(v -> v.dataCoverage().coveragePercentage() == highest)
                .map(VillageComparisonResponse.ComparedVillage::villageId)
                .toList();
        List<Long> lowestIds = compared.stream()
                .filter(v -> v.dataCoverage().coveragePercentage() == lowest)
                .map(VillageComparisonResponse.ComparedVillage::villageId)
                .toList();

        List<String> allDimNames = List.of("Geography", "Population", "History", "Heritage", "Economy", "Facilities");
        List<String> coveredByAll = new ArrayList<>();
        List<String> missingInAll = new ArrayList<>();

        for (String dim : allDimNames) {
            boolean allCovered = compared.stream().allMatch(v ->
                    v.dataCoverage().dimensions().stream()
                            .anyMatch(d -> d.category().equals(dim) && d.covered()));
            boolean allMissing = compared.stream().allMatch(v ->
                    v.dataCoverage().dimensions().stream()
                            .anyMatch(d -> d.category().equals(dim) && !d.covered()));
            if (allCovered) {
                coveredByAll.add(dim);
            }
            if (allMissing) {
                missingInAll.add(dim);
            }
        }

        return new VillageComparisonResponse.CoverageComparison(
                highest,
                lowest,
                highest - lowest,
                highestIds,
                lowestIds,
                List.copyOf(coveredByAll),
                List.copyOf(missingInAll)
        );
    }
}
