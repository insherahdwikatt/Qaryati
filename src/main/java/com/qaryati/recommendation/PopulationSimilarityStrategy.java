package com.qaryati.recommendation;

import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Computes normalized population-scale similarity using ratio normalization {@code min / max}
 * over unambiguous, non-superseded approved population evidence within a 5-year reference window
 * and with compatible {@code comparisonContext} strings.
 *
 * <p><b>Conservative comparison-context comparability policy (aligned with ADR-005):</b>
 * <ol>
 *   <li>Both villages must provide a non-blank {@code comparisonContext}.</li>
 *   <li>Contexts are considered compatible when their stripped text matches verbatim, OR when
 *       abstracting each village's own primary Arabic/English name (boundary-safe, length &gt;= 2)
 *       produces identical templates with non-empty shared methodology text remaining.</li>
 *   <li>When contexts do not match under this rule, the dimension is marked non-comparable
 *       ({@code comparable = false, score = null}) without claiming either semantic equivalence
 *       or methodological difference.</li>
 * </ol>
 * Competing approved claims are never silently collapsed into a canonical figure.
 */
@Component
@Order(6)
public class PopulationSimilarityStrategy implements SimilarityDimensionStrategy {

    public static final String KEY = "population";
    public static final double WEIGHT = 0.10;
    public static final int MAX_REFERENCE_YEAR_GAP = 5;

    private static final String LOCALITY_SENTINEL = "\u0000LOCALITY\u0000";
    private static final Pattern HAS_ALPHANUMERIC = Pattern.compile("[\\p{L}\\p{N}]");

    enum ContextMatch {
        EXACT,
        LOCALITY_TEMPLATED,
        UNVERIFIED
    }

    @Override
    public String dimensionKey() {
        return KEY;
    }

    @Override
    public double baseWeight() {
        return WEIGHT;
    }

    @Override
    public DimensionEvaluation evaluate(VillageFeatureProfile target, VillageFeatureProfile candidate) {
        var p1 = target.population();
        var p2 = candidate.population();

        if (p1 == null || p2 == null || p1.latestYear() == null || p2.latestYear() == null) {
            return DimensionEvaluation.notComparable(
                    KEY,
                    WEIGHT,
                    "Approved population evidence is missing for one or both villages."
            );
        }

        if (p1.hasCompetingClaims() || p2.hasCompetingClaims()
                || !p1.hasUnambiguousValue() || !p2.hasUnambiguousValue()) {
            return DimensionEvaluation.notComparable(
                    KEY,
                    WEIGHT,
                    "Latest approved population evidence includes competing claims; no canonical figure is selected."
            );
        }

        int yearGap = Math.abs(p1.latestYear() - p2.latestYear());
        if (yearGap > MAX_REFERENCE_YEAR_GAP) {
            return DimensionEvaluation.notComparable(
                    KEY,
                    WEIGHT,
                    String.format(
                            Locale.ROOT,
                            "Latest approved population years (%d vs %d) differ by more than %d years.",
                            p1.latestYear(),
                            p2.latestYear(),
                            MAX_REFERENCE_YEAR_GAP
                    )
            );
        }

        if (p1.comparisonContext() == null || p1.comparisonContext().isBlank()
                || p2.comparisonContext() == null || p2.comparisonContext().isBlank()) {
            return DimensionEvaluation.notComparable(
                    KEY,
                    WEIGHT,
                    "Approved population comparison context is missing for one or both villages."
            );
        }

        ContextMatch contextMatch = assessContextCompatibility(
                target, p1.comparisonContext(),
                candidate, p2.comparisonContext()
        );
        if (contextMatch == ContextMatch.UNVERIFIED) {
            return DimensionEvaluation.notComparable(
                    KEY,
                    WEIGHT,
                    "Approved population comparison contexts differ in wording; compatibility cannot be "
                            + "established automatically without asserting unverified semantic equivalence."
            );
        }

        long v1 = p1.unambiguousValue();
        long v2 = p2.unambiguousValue();
        long max = Math.max(v1, v2);
        double score = max == 0L ? 1.0 : (double) Math.min(v1, v2) / (double) max;

        String yearLabel = p1.latestYear().equals(p2.latestYear())
                ? String.valueOf(p1.latestYear())
                : p1.latestYear() + "/" + p2.latestYear();

        String contextBasis = contextMatch == ContextMatch.EXACT
                ? "matching comparison context"
                : "matching comparison context after abstracting village names";

        String explanation = String.format(
                Locale.ROOT,
                "Comparable approved population scale (%s, %s): %,d vs %,d.",
                yearLabel,
                contextBasis,
                v1,
                v2
        );

        return new DimensionEvaluation(
                KEY,
                true,
                score,
                WEIGHT,
                null,
                List.of(),
                explanation
        );
    }

    static ContextMatch assessContextCompatibility(
            VillageFeatureProfile target,
            String targetContext,
            VillageFeatureProfile candidate,
            String candidateContext
    ) {
        String c1 = targetContext.strip();
        String c2 = candidateContext.strip();
        if (c1.equals(c2)) {
            return ContextMatch.EXACT;
        }

        String t1 = abstractOwnLocalityName(c1, target.nameAr(), target.nameEn());
        String t2 = abstractOwnLocalityName(c2, candidate.nameAr(), candidate.nameEn());

        if (!t1.equals(c1) && !t2.equals(c2) && t1.equals(t2)) {
            String withoutPlaceholder = t1.replace(LOCALITY_SENTINEL, "");
            if (HAS_ALPHANUMERIC.matcher(withoutPlaceholder).find()) {
                return ContextMatch.LOCALITY_TEMPLATED;
            }
        }

        return ContextMatch.UNVERIFIED;
    }

    private static String abstractOwnLocalityName(String context, String nameAr, String nameEn) {
        List<String> names = new ArrayList<>(2);
        if (nameAr != null && nameAr.strip().length() >= 2) {
            names.add(nameAr.strip());
        }
        if (nameEn != null && nameEn.strip().length() >= 2) {
            names.add(nameEn.strip());
        }
        names.sort(Comparator.comparingInt(String::length).reversed());

        String result = context;
        for (String name : names) {
            // Boundary-safe replacement: avoid matching inside unrelated words (e.g. "Al" inside "Total").
            Pattern pattern = Pattern.compile(
                    "(?<![\\p{L}\\p{N}])" + Pattern.quote(name) + "(?![\\p{L}\\p{N}])",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE
            );
            result = pattern.matcher(result).replaceAll(LOCALITY_SENTINEL);
        }
        return result;
    }
}
