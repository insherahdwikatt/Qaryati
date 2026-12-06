package com.qaryati.recommendation;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Transactional
class RecommendationIntegrationTest {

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

    private long createSource() {
        return insertId(
                "INSERT INTO sources (title) VALUES (?) RETURNING id",
                "Source " + UUID.randomUUID()
        );
    }

    private long createGovernorate(String nameAr, String nameEn) {
        return insertId(
                "INSERT INTO governorates (name_ar, name_en) VALUES (?, ?) RETURNING id",
                nameAr, nameEn
        );
    }

    private long createVillage(Long govId, String nameAr, String nameEn,
                               BigDecimal lat, BigDecimal lon, BigDecimal area) {
        return insertId(
                """
                INSERT INTO villages (governorate_id, name_ar, name_en, latitude, longitude, land_area_km2)
                VALUES (?, ?, ?, ?, ?, ?) RETURNING id
                """,
                govId, nameAr, nameEn, lat, lon, area
        );
    }

    private void addApprovedEconomy(long villageId, long sourceId, long author, long reviewer, String type) {
        jdbc.update(
                """
                INSERT INTO economic_activities (
                    village_id, source_id, activity_type, name,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, ?, 'Activity', 'APPROVED', ?, true, ?, now())
                """,
                villageId, sourceId, type, author, reviewer
        );
    }

    private void addApprovedHeritage(long villageId, long sourceId, long author, long reviewer, String type) {
        jdbc.update(
                """
                INSERT INTO heritage_items (
                    village_id, source_id, item_type, name,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, ?, 'Heritage', 'APPROVED', ?, true, ?, now())
                """,
                villageId, sourceId, type, author, reviewer
        );
    }

    private void addApprovedPopulation(long villageId, long sourceId, long author, long reviewer,
                                       long value, int year, String context) {
        jdbc.update(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at
                ) VALUES (?, ?, ?, ?, 'APPROVED', ?, true, ?, ?, now())
                """,
                villageId, sourceId, value, year, author, context, reviewer
        );
    }

    @Test
    void recommendsSimilarApprovedVillagesInDeterministicOrderAndExcludesSelfAndUnapproved() throws Exception {
        long author = createUser("author");
        long reviewer = createUser("reviewer");
        long sourceA = createSource();
        long sourceB = createSource();
        long bethlehem = createGovernorate("بيت لحم", "Bethlehem");
        long nablus = createGovernorate("نابلس", "Nablus");

        long targetId = createVillage(bethlehem, "بتير اختبار", "Test Battir",
                new BigDecimal("31.7195"), new BigDecimal("35.1410"), new BigDecimal("8.0"));
        long strongMatchId = createVillage(bethlehem, "حوسان اختبار", "Test Husan",
                new BigDecimal("31.7100"), new BigDecimal("35.1340"), new BigDecimal("7.5"));
        long distantMatchId = createVillage(nablus, "سبسطية اختبار", "Test Sebastia",
                new BigDecimal("32.2760"), new BigDecimal("35.1970"), new BigDecimal("5.0"));
        long demoId = createVillage(bethlehem, PublicVillageVisibility.DEMO_NAME_AR,
                PublicVillageVisibility.DEMO_NAME_EN,
                new BigDecimal("31.7195"), new BigDecimal("35.1410"), new BigDecimal("8.0"));

        // Target evidence
        addApprovedEconomy(targetId, sourceA, author, reviewer, "Agriculture");
        addApprovedHeritage(targetId, sourceA, author, reviewer, "Archaeological site");
        addApprovedPopulation(targetId, sourceA, author, reviewer, 4600, 2017, "PCBS locality");

        // Strong match: close, same normalized categories, similar population
        addApprovedEconomy(strongMatchId, sourceA, author, reviewer, "agriculture");
        addApprovedHeritage(strongMatchId, sourceA, author, reviewer, "ARCHAEOLOGICAL_SITE");
        addApprovedPopulation(strongMatchId, sourceA, author, reviewer, 4400, 2017, "PCBS locality");

        // Distant match: shares heritage category with different capitalization, far away
        addApprovedEconomy(distantMatchId, sourceA, author, reviewer, "trade");
        addApprovedHeritage(distantMatchId, sourceA, author, reviewer, "archaeological_site");
        addApprovedPopulation(distantMatchId, sourceA, author, reviewer, 2500, 2017, "PCBS locality");

        // Measure baseline excludedForInsufficientEvidence before adding unapprovedOnlyId
        String beforeJson = mvc.perform(get("/api/v1/villages/" + targetId + "/recommendations").param("limit", "5"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        int excludedBefore = com.jayway.jsonpath.JsonPath.read(beforeJson, "$.excludedForInsufficientEvidence");

        long unapprovedOnlyId = createVillage(bethlehem, "قرية غير معتمدة", "Unapproved Only",
                new BigDecimal("31.7195"), new BigDecimal("35.1410"), null);

        // Unapproved / pending / rejected / legacy evidence ONLY (must NOT become comparable)
        jdbc.update(
                """
                INSERT INTO economic_activities (
                    village_id, source_id, activity_type, name,
                    verification_status, created_by, workflow_managed
                ) VALUES (?, ?, 'Agriculture', 'Pending', 'PENDING', ?, true)
                """,
                unapprovedOnlyId, sourceA, author
        );
        jdbc.update(
                """
                INSERT INTO heritage_items (
                    village_id, source_id, item_type, name,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at, decision_reason
                ) VALUES (?, ?, 'Archaeological site', 'Rejected', 'REJECTED', ?, true, ?, now(), 'Not verified')
                """,
                unapprovedOnlyId, sourceB, author, reviewer
        );
        jdbc.update(
                """
                INSERT INTO facilities (village_id, facility_type, name, workflow_managed)
                VALUES (?, 'school', 'Legacy school', false)
                """,
                unapprovedOnlyId
        );

        // Synthetic demo village has identical data but MUST be excluded
        addApprovedEconomy(demoId, sourceA, author, reviewer, "Agriculture");
        addApprovedHeritage(demoId, sourceA, author, reviewer, "Archaeological site");
        addApprovedPopulation(demoId, sourceA, author, reviewer, 4600, 2017, "PCBS locality");

        mvc.perform(get("/api/v1/villages/" + targetId + "/recommendations").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.targetVillageId").value(targetId))
                .andExpect(jsonPath("$.limit").value(5))
                .andExpect(jsonPath("$.disclaimer", containsString("not probabilities")))
                .andExpect(jsonPath("$.recommendations.length()").value(2))
                .andExpect(jsonPath("$.recommendations[0].villageId").value(strongMatchId))
                .andExpect(jsonPath("$.recommendations[1].villageId").value(distantMatchId))
                .andExpect(jsonPath("$.recommendations[0].similarityScore", greaterThan(0.9)))
                .andExpect(jsonPath("$.recommendations[0].distanceKm", lessThan(2.0)))
                .andExpect(jsonPath("$.recommendations[0].sharedCharacteristics", not(empty())))
                .andExpect(jsonPath("$.recommendations[0].explanations", not(empty())))
                .andExpect(jsonPath("$.recommendations[*].villageId", not(hasItem((int) targetId))))
                .andExpect(jsonPath("$.recommendations[*].villageId", not(hasItem((int) demoId))))
                .andExpect(jsonPath("$.recommendations[*].villageId", not(hasItem((int) unapprovedOnlyId))))
                .andExpect(jsonPath("$.excludedForInsufficientEvidence").value(excludedBefore + 1));
    }

    @Test
    void respectsSupersededPopulationRevisionsAndCompetingClaims() throws Exception {
        long author = createUser("author");
        long reviewer = createUser("reviewer");
        long sourceA = createSource();
        long sourceB = createSource();
        long govId = createGovernorate("بيت لحم", "Bethlehem");

        long targetId = createVillage(govId, "قرية أ", "Village A",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null);
        long candidateId = createVillage(govId, "قرية ب", "Village B",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null);

        addApprovedEconomy(targetId, sourceA, author, reviewer, "agriculture");
        addApprovedEconomy(candidateId, sourceA, author, reviewer, "agriculture");

        // Target has original approved record (1000) superseded by approved correction (4000)
        long origId = insertId(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at, revision
                ) VALUES (?, ?, 1000, 2017, 'APPROVED', ?, true, 'PCBS', ?, now(), 0)
                RETURNING id
                """,
                targetId, sourceA, author, reviewer
        );
        jdbc.update(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at, revision, supersedes_id
                ) VALUES (?, ?, 4000, 2017, 'APPROVED', ?, true, 'PCBS', ?, now(), 1, ?)
                """,
                targetId, sourceA, author, reviewer, origId
        );

        // Candidate has two COMPETING approved claims from different sources (4000 and 4500)
        addApprovedPopulation(candidateId, sourceA, author, reviewer, 4000, 2017, "PCBS");
        addApprovedPopulation(candidateId, sourceB, author, reviewer, 4500, 2017, "PCBS");

        mvc.perform(get("/api/v1/villages/" + targetId + "/recommendations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations.length()").value(1))
                .andExpect(jsonPath("$.recommendations[0].dimensionScores[?(@.dimension == 'population')].comparable")
                        .value(contains(false)));
    }

    @Test
    void enforcesPopulationContextCompatibilityEndToEnd() throws Exception {
        long author = createUser("author");
        long reviewer = createUser("reviewer");
        long source = createSource();
        long govId = createGovernorate("بيت لحم", "Bethlehem");

        long targetId = createVillage(govId, "بتير سياق", "Context Battir",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null);
        long templatedMatchId = createVillage(govId, "حوسان سياق", "Context Husan",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null);
        long incompatibleContextId = createVillage(govId, "أرطاس سياق", "Context Artas",
                new BigDecimal("31.72"), new BigDecimal("35.14"), null);

        addApprovedEconomy(targetId, source, author, reviewer, "agriculture");
        addApprovedEconomy(templatedMatchId, source, author, reviewer, "agriculture");
        addApprovedEconomy(incompatibleContextId, source, author, reviewer, "agriculture");

        addApprovedPopulation(targetId, source, author, reviewer, 4000, 2017,
                "Usual resident persons; Context Battir locality (PCBS 2017)");
        addApprovedPopulation(templatedMatchId, source, author, reviewer, 4000, 2017,
                "Usual resident persons; Context Husan locality (PCBS 2017)");
        addApprovedPopulation(incompatibleContextId, source, author, reviewer, 1200, 2017,
                "Households; Context Artas locality (PCBS 2017)");

        mvc.perform(get("/api/v1/villages/" + targetId + "/recommendations").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.recommendations[?(@.villageId == " + templatedMatchId
                        + ")].dimensionScores[?(@.dimension == 'population')].comparable")
                        .value(contains(true)))
                .andExpect(jsonPath("$.recommendations[?(@.villageId == " + incompatibleContextId
                        + ")].dimensionScores[?(@.dimension == 'population')].comparable")
                        .value(contains(false)));
    }

    @Test
    void returnsNotFoundForUnknownOrSyntheticDemoVillage() throws Exception {
        long demoId = createVillage(null, PublicVillageVisibility.DEMO_NAME_AR,
                PublicVillageVisibility.DEMO_NAME_EN, null, null, null);

        mvc.perform(get("/api/v1/villages/" + Long.MAX_VALUE + "/recommendations"))
                .andExpect(status().isNotFound());

        mvc.perform(get("/api/v1/villages/" + demoId + "/recommendations"))
                .andExpect(status().isNotFound());
    }

    @Test
    void validatesPathAndLimitParametersAndDeniesUnsafeMethods() throws Exception {
        long govId = createGovernorate("بيت لحم", "Bethlehem");
        long villageId = createVillage(govId, "قرية", "Village", null, null, null);

        mvc.perform(get("/api/v1/villages/0/recommendations"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        mvc.perform(get("/api/v1/villages/" + villageId + "/recommendations").param("limit", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("limit"));

        mvc.perform(get("/api/v1/villages/" + villageId + "/recommendations").param("limit", "25"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("limit"));

        mvc.perform(get("/api/v1/villages/" + villageId + "/recommendations").param("limit", "abc"))
                .andExpect(status().isBadRequest());

        // Public GET works for authenticated users too, while POST is explicitly denied
        mvc.perform(get("/api/v1/villages/" + villageId + "/recommendations")
                        .with(user("contributor").roles("CONTRIBUTOR")))
                .andExpect(status().isOk());

        mvc.perform(post("/api/v1/villages/" + villageId + "/recommendations")
                        .with(user("admin").roles("ADMINISTRATOR"))
                        .with(csrf()))
                .andExpect(status().isForbidden());
    }
}
