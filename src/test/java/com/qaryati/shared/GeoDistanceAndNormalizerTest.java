package com.qaryati.shared;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GeoDistanceAndNormalizerTest {

    @Test
    void haversineComputesZeroForIdenticalPointsAndExpectedRegionalDistance() {
        assertEquals(0.0, GeoDistance.haversineKm(31.7195, 35.1410, 31.7195, 35.1410), 1e-6);
        assertNull(GeoDistance.haversineKm(null, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE));
        // Battir (31.71945, 35.14103) to Sebastia (32.2760, 35.1970) is ~62 km
        double km = GeoDistance.haversineKm(
                new BigDecimal("31.71945"), new BigDecimal("35.14103"),
                new BigDecimal("32.2760"), new BigDecimal("35.1970")
        );
        assertTrue(km > 60.0 && km < 64.0, "Expected ~62 km, got " + km);
    }

    @Test
    void categoryNormalizerUnifiesCaseSpacingHyphensAndIgnoresBlanks() {
        assertEquals("archaeological_site", CategoryNormalizer.normalize("Archaeological site"));
        assertEquals("archaeological_site", CategoryNormalizer.normalize("ARCHAEOLOGICAL_SITE"));
        assertEquals("archaeological_site", CategoryNormalizer.normalize("  archaeological - site  "));
        assertNull(CategoryNormalizer.normalize(null));
        assertNull(CategoryNormalizer.normalize("   "));
        assertNull(CategoryNormalizer.normalize("___"));

        Set<String> set = CategoryNormalizer.normalizeAll(List.of("School", "SCHOOL", "  ", "health-clinic"));
        assertEquals(Set.of("school", "health_clinic"), set);
    }
}
