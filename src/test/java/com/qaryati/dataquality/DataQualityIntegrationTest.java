
package com.qaryati.dataquality;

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

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Transactional
class DataQualityIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private long insert(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    private long createVillage() {
        return insert(
                """
                INSERT INTO villages (name_ar)
                VALUES (?) RETURNING id
                """,
                "Test village " + UUID.randomUUID()
        );
    }

    private String path(long villageId) {
        return "/api/v1/villages/" + villageId
                + "/data-quality";
    }

    @Test
    void shouldReturnZeroCoverageForEmptyVillage()
            throws Exception {

        long villageId = createVillage();

        mvc.perform(get(path(villageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.villageId")
                        .value(villageId))
                .andExpect(jsonPath("$.coveragePercentage")
                        .value(0))
                .andExpect(jsonPath("$.coveredDimensions")
                        .value(0))
                .andExpect(jsonPath("$.totalDimensions")
                        .value(6))
                .andExpect(jsonPath("$.dimensions.length()")
                        .value(6));
    }

    @Test
    void shouldCountOnlyApprovedEvidence()
            throws Exception {

        long villageId = createVillage();

        long author = insert(
                """
                INSERT INTO users (username, enabled)
                VALUES (?, true) RETURNING id
                """,
                "author-" + UUID.randomUUID()
        );

        long reviewer = insert(
                """
                INSERT INTO users (username, enabled)
                VALUES (?, true) RETURNING id
                """,
                "reviewer-" + UUID.randomUUID()
        );

        long source = insert(
                """
                INSERT INTO sources (title)
                VALUES (?) RETURNING id
                """,
                "Test source " + UUID.randomUUID()
        );

        jdbc.update(
                """
                UPDATE villages
                SET latitude = 32.22, longitude = 35.26
                WHERE id = ?
                """,
                villageId
        );

        // Approved population record
        jdbc.update(
                """
                INSERT INTO population_records (
                    village_id, source_id,
                    population_value, reference_year,
                    verification_status, created_by,
                    workflow_managed, comparison_context,
                    reviewed_by, reviewed_at
                )
                VALUES (
                    ?, ?, 1500, 2017,
                    'APPROVED', ?, true,
                    'Test locality', ?, now()
                )
                """,
                villageId, source, author, reviewer
        );

        // Approved history entry
        jdbc.update(
                """
                INSERT INTO history_entries (
                    village_id, source_id, description,
                    verification_status, created_by,
                    workflow_managed, reviewed_by,
                    reviewed_at
                )
                VALUES (
                    ?, ?, 'Approved historical evidence',
                    'APPROVED', ?, true, ?, now()
                )
                """,
                villageId, source, author, reviewer
        );

        // Pending heritage item
        jdbc.update(
                """
                INSERT INTO heritage_items (
                    village_id, source_id, name,
                    verification_status, created_by,
                    workflow_managed
                )
                VALUES (
                    ?, ?, 'Pending heritage',
                    'PENDING', ?, true
                )
                """,
                villageId, source, author
        );

        // Rejected economic activity
        jdbc.update(
                """
                INSERT INTO economic_activities (
                    village_id, source_id, name,
                    verification_status, created_by,
                    workflow_managed, reviewed_by,
                    reviewed_at, decision_reason
                )
                VALUES (
                    ?, ?, 'Rejected activity',
                    'REJECTED', ?, true, ?, now(),
                    'Insufficient evidence'
                )
                """,
                villageId, source, author, reviewer
        );

        // Legacy facility outside the review workflow
        jdbc.update(
                """
                INSERT INTO facilities (
                    village_id, name, workflow_managed
                )
                VALUES (?, 'Legacy facility', false)
                """,
                villageId
        );

        mvc.perform(get(path(villageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.coveragePercentage")
                        .value(50))
                .andExpect(jsonPath("$.coveredDimensions")
                        .value(3))
                .andExpect(jsonPath("$.dimensions[0].covered")
                        .value(true))
                .andExpect(jsonPath("$.dimensions[1].approvedRecordCount")
                        .value(1))
                .andExpect(jsonPath("$.dimensions[2].approvedRecordCount")
                        .value(1))
                .andExpect(jsonPath("$.dimensions[3].approvedRecordCount")
                        .value(0))
                .andExpect(jsonPath("$.dimensions[4].approvedRecordCount")
                        .value(0))
                .andExpect(jsonPath("$.dimensions[5].approvedRecordCount")
                        .value(0));
    }

    @Test
    void shouldReturnNotFoundForUnknownVillage()
            throws Exception {

        mvc.perform(get(path(Long.MAX_VALUE)))
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldExcludeSyntheticDemoVillage()
            throws Exception {

        long villageId = insert(
                """
                INSERT INTO villages (name_ar, name_en)
                VALUES (?, ?) RETURNING id
                """,
                PublicVillageVisibility.DEMO_NAME_AR,
                PublicVillageVisibility.DEMO_NAME_EN
        );

        mvc.perform(get(path(villageId)))
                .andExpect(status().isNotFound());
    }
}
