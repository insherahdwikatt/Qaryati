package com.qaryati.comparison;

import com.qaryati.PostgresTestConfiguration;
import com.qaryati.village.PublicVillageVisibility;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Transactional
class VillageComparisonIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private long insertId(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long createUser(String prefix) {
        return insertId(
                "INSERT INTO users (username, enabled) VALUES (?, true) RETURNING id",
                prefix + "-" + UUID.randomUUID()
        );
    }

    private long createSource(String title) {
        return insertId(
                "INSERT INTO sources (title, source_type, url) VALUES (?, 'report', 'https://private.example.test/secret') RETURNING id",
                title + " " + UUID.randomUUID()
        );
    }

    private long createGovernorate(String nameAr, String nameEn) {
        return insertId(
                "INSERT INTO governorates (name_ar, name_en) VALUES (?, ?) RETURNING id",
                nameAr, nameEn
        );
    }

    private long createVillage(Long govId, String nameAr, String nameEn,
                               BigDecimal lat, BigDecimal lon, BigDecimal elevation, BigDecimal area) {
        return insertId(
                """
                INSERT INTO villages (governorate_id, name_ar, name_en, latitude, longitude, elevation_m, land_area_km2)
                VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
                """,
                govId, nameAr, nameEn, lat, lon, elevation, area
        );
    }

    @Test
    void comparesVillagesPreservingCompetingClaimsRevisionsAndExcludesUnpublishedEvidence() throws Exception {
        long author = createUser("author");
        long reviewer = createUser("reviewer");
        long sourceA = createSource("PCBS Report A");
        long sourceB = createSource("ARIJ Report B");
        long govId = createGovernorate("بيت لحم", "Bethlehem");

        long v1 = createVillage(govId, "بتير مقارنة", "Compare Battir",
                new BigDecimal("31.7195"), new BigDecimal("35.1410"),
                new BigDecimal("761"), new BigDecimal("8.0"));
        long v2 = createVillage(govId, "أرطاس مقارنة", "Compare Artas",
                new BigDecimal("31.6889"), new BigDecimal("35.1847"),
                new BigDecimal("695"), new BigDecimal("4.3"));
        long v3 = createVillage(govId, "قرية ناقصة", "Minimal Village",
                null, null, null, null);

        // v1: 2007 approved (3800) + 2017 approved (4600) superseded by approved correction (4700), same context
        jdbc.update(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year, notes,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at, revision
                ) VALUES (?, ?, 3800, 2007, 'PRIVATE_INTERNAL_NOTE_1', 'APPROVED', ?, true, 'PCBS locality', ?, now(), 0)
                """,
                v1, sourceA, author, reviewer
        );
        long orig2017 = insertId(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at, revision
                ) VALUES (?, ?, 4600, 2017, 'APPROVED', ?, true, 'PCBS locality', ?, now(), 0)
                RETURNING id
                """,
                v1, sourceA, author, reviewer
        );
        jdbc.update(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at, revision, supersedes_id
                ) VALUES (?, ?, 4700, 2017, 'APPROVED', ?, true, 'PCBS locality', ?, now(), 1, ?)
                """,
                v1, sourceA, author, reviewer, orig2017
        );
        // v1 pending & legacy records that MUST NOT appear
        jdbc.update(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context
                ) VALUES (?, ?, 99999, 2024, 'PENDING', ?, true, 'PCBS locality')
                """,
                v1, sourceB, author
        );
        jdbc.update(
                """
                INSERT INTO economic_activities (
                    village_id, source_id, activity_type, name,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, 'Agriculture', 'زراعة الزيتون', 'APPROVED', ?, true, ?, now())
                """,
                v1, sourceA, author, reviewer
        );
        jdbc.update(
                """
                INSERT INTO economic_activities (
                    village_id, source_id, activity_type, name,
                    verification_status, created_by, workflow_managed
                ) VALUES (?, ?, 'secret_pending', 'نشاط غير معتمد', 'PENDING', ?, true)
                """,
                v1, sourceA, author
        );

        // v2: Competing approved claims for 2017 (5100 vs 5600)
        jdbc.update(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at
                ) VALUES (?, ?, 5100, 2017, 'APPROVED', ?, true, 'PCBS locality', ?, now())
                """,
                v2, sourceA, author, reviewer
        );
        jdbc.update(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at
                ) VALUES (?, ?, 5600, 2017, 'APPROVED', ?, true, 'PCBS locality', ?, now())
                """,
                v2, sourceB, author, reviewer
        );
        jdbc.update(
                """
                INSERT INTO economic_activities (
                    village_id, source_id, activity_type, name,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, 'AGRICULTURE', 'البساتين', 'APPROVED', ?, true, ?, now())
                """,
                v2, sourceB, author, reviewer
        );

        // v3: Legacy facility only (unmanaged -> excluded)
        jdbc.update(
                "INSERT INTO facilities (village_id, facility_type, name, workflow_managed) VALUES (?, 'school', 'Legacy', false)",
                v3
        );

        mvc.perform(get("/api/v1/villages/compare").param("ids", v1 + "," + v2 + "," + v3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedVillageIds", contains((int) v1, (int) v2, (int) v3)))
                .andExpect(jsonPath("$.villages.length()").value(3))
                // v1 uses superseded-aware latest value 4700 (not 4600, not pending 99999)
                .andExpect(jsonPath("$.villages[0].population.latestStatus").value("SINGLE_CLAIM"))
                .andExpect(jsonPath("$.villages[0].population.latestUnambiguousValue").value(4700))
                .andExpect(jsonPath("$.villages[0].population.effectiveApprovedClaimCount").value(2))
                .andExpect(jsonPath("$.villages[0].economy.approvedRecordCount").value(1))
                // v2 preserves competing claims without picking a canonical value
                .andExpect(jsonPath("$.villages[1].population.latestStatus").value("COMPETING_CLAIMS"))
                .andExpect(jsonPath("$.villages[1].population.latestUnambiguousValue").value(nullValue()))
                .andExpect(jsonPath("$.villages[1].population.latestMinValue").value(5100))
                .andExpect(jsonPath("$.villages[1].population.latestMaxValue").value(5600))
                .andExpect(jsonPath("$.villages[1].population.hasCompetingClaims").value(true))
                // v3 ignores legacy facility
                .andExpect(jsonPath("$.villages[2].facilities.approvedRecordCount").value(0))
                .andExpect(jsonPath("$.villages[2].population.latestStatus").value("MISSING"))
                .andExpect(jsonPath("$.villages[2].dataCoverage.coveragePercentage").value(0))
                // Derived insights
                .andExpect(jsonPath("$.insights.sameGovernorate").value(true))
                .andExpect(jsonPath("$.insights.pairwiseDistances.length()").value(3))
                .andExpect(jsonPath("$.insights.pairwiseDistances[0].comparable").value(true))
                .andExpect(jsonPath("$.insights.pairwiseDistances[1].comparable").value(false))
                .andExpect(jsonPath("$.insights.populationDensities[0].status").value("INDICATIVE_UNVERIFIED_ALIGNMENT"))
                .andExpect(jsonPath("$.insights.populationDensities[0].comparable").value(false))
                .andExpect(jsonPath("$.insights.populationDensities[0].boundaryAndPeriodVerified").value(false))
                .andExpect(jsonPath("$.insights.populationDensities[0].densityPerKm2").value(587.5))
                .andExpect(jsonPath("$.insights.populationDensities[0].limitation", containsString("boundary")))
                .andExpect(jsonPath("$.insights.populationDensities[1].status").value("COMPETING_POPULATION_CLAIMS"))
                .andExpect(jsonPath("$.insights.populationDensities[2].status").value("MISSING_POPULATION"))
                .andExpect(jsonPath("$.insights.populationGrowths[0].status").value("AVAILABLE"))
                .andExpect(jsonPath("$.insights.populationGrowths[0].earliestPopulation").value(3800))
                .andExpect(jsonPath("$.insights.populationGrowths[0].latestPopulation").value(4700))
                // Never leak private notes or restricted source URLs
                .andExpect(content().string(not(containsString("PRIVATE_INTERNAL_NOTE_1"))))
                .andExpect(content().string(not(containsString("private.example.test"))));
    }

    @Test
    void validatesIdsCountDuplicatesFormatUnknownAndDemoVillages() throws Exception {
        long govId = createGovernorate("رام الله", "Ramallah");
        long v1 = createVillage(govId, "قرية 1", "V1", null, null, null, null);
        long v2 = createVillage(govId, "قرية 2", "V2", null, null, null, null);
        long v3 = createVillage(govId, "قرية 3", "V3", null, null, null, null);
        long v4 = createVillage(govId, "قرية 4", "V4", null, null, null, null);
        long v5 = createVillage(govId, "قرية 5", "V5", null, null, null, null);
        long demoId = createVillage(govId, PublicVillageVisibility.DEMO_NAME_AR,
                PublicVillageVisibility.DEMO_NAME_EN, null, null, null, null);

        // Missing ids
        mvc.perform(get("/api/v1/villages/compare"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("ids"));

        // Fewer than 2
        mvc.perform(get("/api/v1/villages/compare").param("ids", String.valueOf(v1)))
                .andExpect(status().isBadRequest());

        // More than 4
        mvc.perform(get("/api/v1/villages/compare")
                        .param("ids", v1 + "," + v2 + "," + v3 + "," + v4 + "," + v5))
                .andExpect(status().isBadRequest());

        // Duplicate IDs
        mvc.perform(get("/api/v1/villages/compare").param("ids", v1 + "," + v1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("ids"));

        mvc.perform(get("/api/v1/villages/compare").param("ids", v1 + "," + v2 + "," + v1))
                .andExpect(status().isBadRequest());

        // Non-positive or non-numeric
        mvc.perform(get("/api/v1/villages/compare").param("ids", v1 + ",0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/villages/compare").param("ids", v1 + ",abc"))
                .andExpect(status().isBadRequest());

        // Unknown village ID -> 404
        mvc.perform(get("/api/v1/villages/compare").param("ids", v1 + "," + Long.MAX_VALUE))
                .andExpect(status().isNotFound());

        // Synthetic demo village -> 404
        mvc.perform(get("/api/v1/villages/compare").param("ids", v1 + "," + demoId))
                .andExpect(status().isNotFound());

        // Valid 4-village comparison succeeds publicly and for authenticated users; POST is denied
        mvc.perform(get("/api/v1/villages/compare")
                        .param("ids", v1 + "," + v2 + "," + v3 + "," + v4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.villages.length()").value(4));

        mvc.perform(post("/api/v1/villages/compare")
                        .with(user("admin").roles("ADMINISTRATOR"))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }
}
