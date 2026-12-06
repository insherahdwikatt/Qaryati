package com.qaryati.recommendation;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class RecommendationScorerTest {

    private final RecommendationScorer scorer = RecommendationScorer.withDefaultStrategies();

    private VillageFeatureProfile profile(
            long id,
            Long govId,
            String nameAr,
            String nameEn,
            BigDecimal lat,
            BigDecimal lon,
            BigDecimal landArea,
            Set<String> economy,
            Set<String> heritage,
            Set<String> history,
            Set<String> facilities,
            VillageFeatureProfile.PopulationSnapshot population
    ) {
        return new VillageFeatureProfile(
                id, govId, "بيت لحم", "Bethlehem",
                nameAr, nameEn,
                lat, lon, landArea, null,
                economy, heritage, history, facilities,
                population
        );
    }

    @Test
    void identicalComparableCharacteristicsScoreOne() {
        var pop = new VillageFeatureProfile.PopulationSnapshot(2017, 4500L, false, 1, "PCBS locality");
        var target = profile(
                1L, 1L, "بتير", "Battir",
                new BigDecimal("31.71945"), new BigDecimal("35.14103"), new BigDecimal("8.50"),
                Set.of("Agriculture", "agriculture_and_livelihoods"),
                Set.of("Archaeological site", "water_system"),
                Set.of("Cultural history"),
                Set.of("school", "health_clinic"),
                pop
        );
        var identical = profile(
                2L, 1L, "قرية مطابقة", "Identical",
                new BigDecimal("31.71945"), new BigDecimal("35.14103"), new BigDecimal("8.50"),
                Set.of("AGRICULTURE", "agriculture and livelihoods"),
                Set.of("ARCHAEOLOGICAL_SITE", "water system"),
                Set.of("cultural_history"),
                Set.of("SCHOOL", "HEALTH_CLINIC"),
                pop
        );

        var eval = scorer.evaluatePair(target, identical);

        assertTrue(eval.sufficientEvidence());
        assertEquals(1.0, eval.similarityScore(), 1e-4);
        assertEquals(0.0, eval.distanceKm(), 1e-4);
        assertEquals(7, eval.comparableDimensions());
        assertEquals(1.0, eval.evidenceCoverage(), 1e-4);
        assertFalse(eval.explanations().isEmpty());
        assertEquals(4, eval.sharedCharacteristics().size());
    }

    @Test
    void completelyDifferentComparableCharacteristicsScoreZeroAndAreNotRecommended() {
        var target = profile(
                1L, 1L, "قرية أ", "Village A",
                null, null, null,
                Set.of("agriculture"),
                Set.of("water_system"),
                Set.of("archaeology"),
                Set.of("school"),
                null
        );
        var disjoint = profile(
                2L, 2L, "قرية ب", "Village B",
                null, null, null,
                Set.of("handicrafts"),
                Set.of("shrine"),
                Set.of("modern_event"),
                Set.of("museum"),
                null
        );

        var eval = scorer.evaluatePair(target, disjoint);

        assertTrue(eval.sufficientEvidence());
        assertEquals(4, eval.comparableDimensions());
        assertEquals(0.0, eval.similarityScore(), 1e-4);
        assertTrue(eval.sharedCharacteristics().isEmpty());

        var response = scorer.recommend(target, List.of(target, disjoint), 5);
        assertEquals(1, response.evaluatedCandidates());
        assertEquals(0, response.excludedForInsufficientEvidence());
        assertTrue(response.recommendations().isEmpty());
    }

    @Test
    void missingCoordinatesRenormalizeWeightsWithoutTreatingMissingAsZero() {
        var target = profile(
                1L, 1L, "قرية أ", "Village A",
                null, null, null,
                Set.of("agriculture"),
                Set.of("archaeological_site"),
                Set.of(),
                Set.of(),
                null
        );
        var candidate = profile(
                2L, 1L, "قرية ب", "Village B",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null,
                Set.of("agriculture"),
                Set.of("archaeological_site"),
                Set.of(),
                Set.of(),
                null
        );

        var eval = scorer.evaluatePair(target, candidate);

        assertTrue(eval.sufficientEvidence());
        assertNull(eval.distanceKm());
        assertEquals(2, eval.comparableDimensions());
        // Base weights 0.20 + 0.15 = 0.35; both score 1.0 so renormalized weighted score must be 1.0
        assertEquals(0.35, eval.evidenceCoverage(), 1e-4);
        assertEquals(1.0, eval.similarityScore(), 1e-4);

        var geoDim = eval.dimensionScores().stream()
                .filter(d -> d.dimension().equals(GeographicDistanceSimilarityStrategy.KEY))
                .findFirst()
                .orElseThrow();
        assertFalse(geoDim.comparable());
        assertNull(geoDim.score());
        assertNull(geoDim.effectiveWeight());
    }

    @Test
    void twoEmptyCategorySetsNeverCountAsEvidenceOfSimilarity() {
        var target = profile(
                1L, 1L, "قرية أ", "Village A",
                null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                null
        );
        var candidate = profile(
                2L, 1L, "قرية ب", "Village B",
                null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                null
        );

        var eval = scorer.evaluatePair(target, candidate);

        assertFalse(eval.sufficientEvidence());
        assertEquals(0, eval.comparableDimensions());
        assertEquals(0.0, eval.evidenceCoverage(), 1e-4);
        assertNull(eval.similarityScore());
        assertTrue(eval.dimensionScores().stream().noneMatch(VillageRecommendationsResponse.DimensionScore::comparable));
    }

    @Test
    void insufficientComparableEvidenceIsExcludedAndReported() {
        // Only geographic coordinates are available (1 dimension < minimum 2).
        var target = profile(
                1L, 1L, "قرية أ", "Village A",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                null
        );
        var geoOnlyCandidate = profile(
                2L, 1L, "قرية ب", "Village B",
                new BigDecimal("31.73"), new BigDecimal("35.15"), null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                null
        );
        // Facilities (0.10) + landArea (0.05) = 0.15 < minimum weight 0.25.
        var weakTarget = profile(
                10L, 1L, "قرية ج", "Village C",
                null, null, new BigDecimal("5.0"),
                Set.of(), Set.of(), Set.of(), Set.of("school"),
                null
        );
        var weakCandidate = profile(
                11L, 1L, "قرية د", "Village D",
                null, null, new BigDecimal("5.0"),
                Set.of(), Set.of(), Set.of(), Set.of("school"),
                null
        );

        var res1 = scorer.recommend(target, List.of(target, geoOnlyCandidate), 5);
        assertEquals(1, res1.evaluatedCandidates());
        assertEquals(1, res1.excludedForInsufficientEvidence());
        assertTrue(res1.recommendations().isEmpty());

        var res2 = scorer.recommend(weakTarget, List.of(weakTarget, weakCandidate), 5);
        assertEquals(1, res2.evaluatedCandidates());
        assertEquals(1, res2.excludedForInsufficientEvidence());
        assertTrue(res2.recommendations().isEmpty());
    }

    @Test
    void competingOrDistantYearPopulationClaimsAreNotCompared() {
        var competing = new VillageFeatureProfile.PopulationSnapshot(2017, null, true, 2, null);
        var single2017 = new VillageFeatureProfile.PopulationSnapshot(2017, 4000L, false, 1, "PCBS");
        var single1997 = new VillageFeatureProfile.PopulationSnapshot(1997, 4000L, false, 1, "PCBS");

        var target = profile(
                1L, 1L, "أ", "A",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null,
                Set.of("agriculture"), Set.of(), Set.of(), Set.of(),
                single2017
        );
        var withCompeting = profile(
                2L, 1L, "ب", "B",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null,
                Set.of("agriculture"), Set.of(), Set.of(), Set.of(),
                competing
        );
        var oldYear = profile(
                3L, 1L, "ج", "C",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null,
                Set.of("agriculture"), Set.of(), Set.of(), Set.of(),
                single1997
        );

        var evalCompeting = scorer.evaluatePair(target, withCompeting);
        var popDim1 = evalCompeting.dimensionScores().stream()
                .filter(d -> d.dimension().equals(PopulationSimilarityStrategy.KEY))
                .findFirst().orElseThrow();
        assertFalse(popDim1.comparable());
        assertNull(popDim1.score());

        var evalOld = scorer.evaluatePair(target, oldYear);
        var popDim2 = evalOld.dimensionScores().stream()
                .filter(d -> d.dimension().equals(PopulationSimilarityStrategy.KEY))
                .findFirst().orElseThrow();
        assertFalse(popDim2.comparable());
        assertNull(popDim2.score());
    }

    @Test
    void populationContextComparabilitySupportsLocalityTemplatesAndRejectsUnverifiedContexts() {
        var strategy = new PopulationSimilarityStrategy();

        // 1. Different English village names inside identical methodology template -> comparable
        var battirEn = profile(1L, 1L, "بتير", "Battir", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 4000L, false, 1,
                        "Usual resident persons; Battir locality (PCBS 2017)"));
        var husanEn = profile(2L, 1L, "حوسان", "Husan", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 5000L, false, 1,
                        "Usual resident persons; Husan locality (PCBS 2017)"));
        var evalEnTemplate = strategy.evaluate(battirEn, husanEn);
        assertTrue(evalEnTemplate.comparable());
        assertEquals(0.8, evalEnTemplate.score(), 1e-4);

        // 2. Different Arabic village names inside identical methodology template -> comparable
        var battirAr = profile(1L, 1L, "بتير", "Battir", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 4000L, false, 1,
                        "سكان تجمع بتير المقيمون (تعداد 2017)"));
        var husanAr = profile(2L, 1L, "حوسان", "Husan", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 4000L, false, 1,
                        "سكان تجمع حوسان المقيمون (تعداد 2017)"));
        var evalArTemplate = strategy.evaluate(battirAr, husanAr);
        assertTrue(evalArTemplate.comparable());
        assertEquals(1.0, evalArTemplate.score(), 1e-4);

        // 3. Different demographic measures (households vs persons) -> NOT comparable
        var households = profile(3L, 1L, "أرطاس", "Artas", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 1000L, false, 1,
                        "Households; Artas locality (PCBS 2017)"));
        var evalDifferentMeasure = strategy.evaluate(battirEn, households);
        assertFalse(evalDifferentMeasure.comparable());
        assertNull(evalDifferentMeasure.score());
        assertTrue(evalDifferentMeasure.explanation().contains("cannot be established automatically"));

        // 4. Different wording/codes (cannot claim semantic equivalence without evidence) -> NOT comparable
        var nablusCode1 = profile(4L, 2L, "سبسطية", "Sebastia", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 3200L, false, 1,
                        "تجمع مستقل؛ رمز PCBS: 150765"));
        var nablusCode2 = profile(5L, 2L, "بورين", "Burin", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 2900L, false, 1,
                        "تجمع مستقل؛ رمز PCBS: 151080"));
        var evalCodes = strategy.evaluate(nablusCode1, nablusCode2);
        assertFalse(evalCodes.comparable());
        assertNull(evalCodes.score());

        // 5. Village-name-only contexts (no shared methodology text remaining) -> NOT comparable
        var nameOnly1 = profile(6L, 1L, "بتير", "Battir", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 4000L, false, 1, "Battir"));
        var nameOnly2 = profile(7L, 1L, "حوسان", "Husan", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 4000L, false, 1, "Husan"));
        assertFalse(strategy.evaluate(nameOnly1, nameOnly2).comparable());

        // 6. Missing/blank comparison context -> NOT comparable
        var blankContext = profile(8L, 1L, "الولجة", "Al-Walaja", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 2600L, false, 1, "   "));
        assertFalse(strategy.evaluate(battirEn, blankContext).comparable());

        // 7. Boundary-safe replacement: short name "Al" must not match inside "Total"
        var shortName = profile(9L, 1L, "آل", "Al", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 2000L, false, 1,
                        "Total population (PCBS 2017)"));
        var otherShort = profile(10L, 1L, "عين", "Ein", null, null, null,
                Set.of(), Set.of(), Set.of(), Set.of(),
                new VillageFeatureProfile.PopulationSnapshot(2017, 2000L, false, 1,
                        "TotEin population (PCBS 2017)"));
        assertFalse(strategy.evaluate(shortName, otherShort).comparable());
    }

    @Test
    void deterministicOrderingAndTieBreakingNeverIncludeSelf() {
        var target = profile(
                1L, 1L, "الهدف", "Target",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null,
                Set.of("agriculture"), Set.of("archaeological_site"), Set.of(), Set.of(),
                null
        );
        // Same similarity score (1.0), higher coverage (3 dims vs 2 dims) -> should rank first
        var higherCoverage = profile(
                50L, 1L, "تغطية أعلى", "Higher Coverage",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null,
                Set.of("agriculture"), Set.of("archaeological_site"), Set.of(), Set.of(),
                null
        );
        // Tie on score (1.0) and coverage (0.35), lower ID should come before higher ID
        var tieLowId = profile(
                10L, 1L, "تعادل أ", "Tie Low ID",
                null, null, null,
                Set.of("agriculture"), Set.of("archaeological_site"), Set.of(), Set.of(),
                null
        );
        var tieHighId = profile(
                20L, 1L, "تعادل ب", "Tie High ID",
                null, null, null,
                Set.of("agriculture"), Set.of("archaeological_site"), Set.of(), Set.of(),
                null
        );

        var response = scorer.recommend(
                target,
                List.of(tieHighId, target, tieLowId, higherCoverage),
                2
        );

        assertEquals(3, response.evaluatedCandidates());
        assertEquals(2, response.recommendations().size());
        assertEquals(50L, response.recommendations().get(0).villageId());
        assertEquals(10L, response.recommendations().get(1).villageId());
        assertTrue(response.recommendations().stream().noneMatch(r -> r.villageId().equals(1L)));
    }
}
