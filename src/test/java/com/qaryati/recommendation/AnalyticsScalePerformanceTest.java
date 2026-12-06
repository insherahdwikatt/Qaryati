package com.qaryati.recommendation;

import com.qaryati.PostgresTestConfiguration;
import com.qaryati.comparison.VillageComparisonService;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Representative PostgreSQL-backed scale evaluation for recommendation and comparison engines
 * across 200 synthetic villages with multi-module approved evidence inside a rolled-back transaction.
 */
@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@Import(PostgresTestConfiguration.class)
@Transactional
class AnalyticsScalePerformanceTest {

    private static final Logger log = LoggerFactory.getLogger(AnalyticsScalePerformanceTest.class);

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RecommendationService recommendationService;

    @Autowired
    private VillageComparisonService comparisonService;

    @Test
    void evaluates200VillageCatalogWithBulkQueriesAndDeterministicResults() {
        long author = jdbc.queryForObject(
                "INSERT INTO users (username, enabled) VALUES (?, true) RETURNING id",
                Long.class, "perf-author-" + UUID.randomUUID()
        );
        long reviewer = jdbc.queryForObject(
                "INSERT INTO users (username, enabled) VALUES (?, true) RETURNING id",
                Long.class, "perf-reviewer-" + UUID.randomUUID()
        );
        long source = jdbc.queryForObject(
                "INSERT INTO sources (title, source_type) VALUES (?, 'report') RETURNING id",
                Long.class, "Perf Source " + UUID.randomUUID()
        );
        long gov = jdbc.queryForObject(
                "INSERT INTO governorates (name_ar, name_en) VALUES ('محافظة اختبار', 'Perf Gov') RETURNING id",
                Long.class
        );

        String[] econTypes = {"agriculture", "trade", "handicrafts", "agriculture_and_tourism"};
        String[] heritageTypes = {"archaeological_site", "religious_site", "water_system", "historic_building"};
        String[] facilityTypes = {"school", "health_clinic", "kindergarten", "museum"};
        String[] historyTypes = {"local_history", "cultural_history", "archaeology", "event"};

        int preExistingVisible = jdbc.queryForObject(
                "SELECT COUNT(*) FROM villages v WHERE " + com.qaryati.village.PublicVillageVisibility.SQL,
                Integer.class
        );

        int villageCount = 200;
        List<Long> ids = new ArrayList<>(villageCount);
        for (int i = 0; i < villageCount; i++) {
            double lat = 31.40 + (i % 20) * 0.04;
            double lon = 35.00 + (i / 20) * 0.03;
            BigDecimal area = BigDecimal.valueOf(2.0 + (i % 15) * 0.5);
            long vid = jdbc.queryForObject(
                    """
                    INSERT INTO villages (governorate_id, name_ar, name_en, latitude, longitude, land_area_km2)
                    VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                    """,
                    Long.class, gov, "قرية قياس " + i, "Perf Village " + i,
                    BigDecimal.valueOf(lat), BigDecimal.valueOf(lon), area
            );
            ids.add(vid);
        }

        // Batch-insert approved records across all 5 content modules
        List<Object[]> econBatch = new ArrayList<>(villageCount);
        List<Object[]> heritageBatch = new ArrayList<>(villageCount);
        List<Object[]> facilityBatch = new ArrayList<>(villageCount);
        List<Object[]> historyBatch = new ArrayList<>(villageCount);
        List<Object[]> popBatch = new ArrayList<>(villageCount);

        for (int i = 0; i < villageCount; i++) {
            long vid = ids.get(i);
            econBatch.add(new Object[]{vid, source, econTypes[i % econTypes.length], "Econ " + i, author, reviewer});
            heritageBatch.add(new Object[]{vid, source, heritageTypes[i % heritageTypes.length], "Her " + i, author, reviewer});
            facilityBatch.add(new Object[]{vid, source, facilityTypes[i % facilityTypes.length], "Fac " + i, author, reviewer});
            historyBatch.add(new Object[]{vid, source, historyTypes[i % historyTypes.length], "Hist " + i, 1950 + (i % 70), author, reviewer});
            popBatch.add(new Object[]{vid, source, 1000L + (i * 50L), 2017, author, "PCBS locality", reviewer});
        }

        jdbc.batchUpdate(
                """
                INSERT INTO economic_activities (
                    village_id, source_id, activity_type, name,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, ?, ?, 'APPROVED', ?, true, ?, now())
                """, econBatch
        );
        jdbc.batchUpdate(
                """
                INSERT INTO heritage_items (
                    village_id, source_id, item_type, name,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, ?, ?, 'APPROVED', ?, true, ?, now())
                """, heritageBatch
        );
        jdbc.batchUpdate(
                """
                INSERT INTO facilities (
                    village_id, source_id, facility_type, name,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, ?, ?, 'APPROVED', ?, true, ?, now())
                """, facilityBatch
        );
        jdbc.batchUpdate(
                """
                INSERT INTO history_entries (
                    village_id, source_id, entry_type, description, event_year,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, ?, ?, ?, 'APPROVED', ?, true, ?, now())
                """, historyBatch
        );
        jdbc.batchUpdate(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at
                ) VALUES (?, ?, ?, ?, 'APPROVED', ?, true, ?, ?, now())
                """, popBatch
        );

        long targetId = ids.get(0);
        List<Long> compareIds = List.of(ids.get(0), ids.get(1), ids.get(2), ids.get(3));

        // Warm up
        for (int i = 0; i < 3; i++) {
            recommendationService.recommend(targetId, 5);
            comparisonService.compare(compareIds);
        }

        // Measure 10 iterations
        int runs = 10;
        long recTotalNanos = 0;
        long cmpTotalNanos = 0;
        VillageRecommendationsResponse lastRec = null;

        for (int i = 0; i < runs; i++) {
            long t0 = System.nanoTime();
            VillageRecommendationsResponse rec = recommendationService.recommend(targetId, 5);
            recTotalNanos += System.nanoTime() - t0;
            if (lastRec != null) {
                assertEquals(lastRec, rec, "Recommendations must be strictly deterministic across runs");
            }
            lastRec = rec;

            long t1 = System.nanoTime();
            var cmp = comparisonService.compare(compareIds);
            cmpTotalNanos += System.nanoTime() - t1;
            assertEquals(4, cmp.villages().size());
            assertEquals(6, cmp.insights().pairwiseDistances().size());
        }

        double recAvgMs = (recTotalNanos / (double) runs) / 1_000_000.0;
        double cmpAvgMs = (cmpTotalNanos / (double) runs) / 1_000_000.0;
        log.info("PERF_MEASUREMENT 200_villages recommend_avg_ms={} compare4_avg_ms={}",
                String.format("%.2f", recAvgMs), String.format("%.2f", cmpAvgMs));

        assertNotNull(lastRec);
        assertEquals(5, lastRec.recommendations().size());
        assertEquals(preExistingVisible + villageCount - 1, lastRec.evaluatedCandidates());
        assertTrue(lastRec.recommendations().stream().noneMatch(r -> r.villageId().equals(targetId)));
    }
}
