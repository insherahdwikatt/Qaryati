package com.qaryati.village;

import org.springframework.data.jpa.domain.Specification;

/** Excludes only the known P7 demo identity, without changing or deleting its data. */
public final class PublicVillageVisibility {
    public static final String DEMO_NAME_AR = "قرية اختبار اصطناعية P7-DEMO";
    public static final String DEMO_NAME_EN = "Synthetic P7 village";

    // Native queries use village alias v. COALESCE keeps real villages with no English name.
    public static final String SQL = "NOT (v.name_ar = '" + DEMO_NAME_AR
            + "' AND COALESCE(v.name_en, '') = '" + DEMO_NAME_EN + "')";

    private PublicVillageVisibility() {}

    public static Specification<Village> visible() {
        return (root, query, cb) -> cb.not(cb.and(
                cb.equal(root.get("nameAr"), DEMO_NAME_AR),
                cb.equal(cb.coalesce(root.get("nameEn"), ""), DEMO_NAME_EN)));
    }
}
