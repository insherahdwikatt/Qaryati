package com.qaryati.timeline;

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

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Transactional
class VillageTimelineIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private long insertId(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    @Test
    void combinesExplicitlyDatedApprovedHistoryAndEffectivePopulationChronologically() throws Exception {
        long author = insertId("INSERT INTO users (username, enabled) VALUES (?, true) RETURNING id",
                "author-" + UUID.randomUUID());
        long reviewer = insertId("INSERT INTO users (username, enabled) VALUES (?, true) RETURNING id",
                "reviewer-" + UUID.randomUUID());
        long source = insertId("INSERT INTO sources (title, source_type, url) VALUES (?, 'report', 'https://hidden.test') RETURNING id",
                "Archive " + UUID.randomUUID());
        long villageId = insertId("INSERT INTO villages (name_ar, name_en) VALUES (?, ?) RETURNING id",
                "بتير خط زمني", "Timeline Battir");

        // Dated approved history (exact date 1949-04-03)
        jdbc.update(
                """
                INSERT INTO history_entries (
                    village_id, source_id, entry_type, title, description, event_date, event_year,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, 'event', 'اتفاقية 1949', 'حدث تاريخي موثق', DATE '1949-04-03', 1949,
                          'APPROVED', ?, true, ?, now())
                """,
                villageId, source, author, reviewer
        );

        // Undated approved history (MUST NOT be given a fabricated date; counted separately)
        jdbc.update(
                """
                INSERT INTO history_entries (
                    village_id, source_id, entry_type, title, description,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, 'overview', 'نظرة عامة', 'وصف بدون تاريخ محدد',
                          'APPROVED', ?, true, ?, now())
                """,
                villageId, source, author, reviewer
        );

        // Pending history (excluded)
        jdbc.update(
                """
                INSERT INTO history_entries (
                    village_id, source_id, entry_type, title, description, event_year,
                    verification_status, created_by, workflow_managed
                ) VALUES (?, ?, 'event', 'مسودة', 'حدث قيد المراجعة', 1967, 'PENDING', ?, true)
                """,
                villageId, source, author
        );

        // Approved population 2017 (superseded by approved revision 1)
        long origPop = insertId(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at, revision
                ) VALUES (?, ?, 4600, 2017, 'APPROVED', ?, true, 'PCBS', ?, now(), 0) RETURNING id
                """,
                villageId, source, author, reviewer
        );
        jdbc.update(
                """
                INSERT INTO population_records (
                    village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at, revision, supersedes_id
                ) VALUES (?, ?, 4696, 2017, 'APPROVED', ?, true, 'PCBS', ?, now(), 1, ?)
                """,
                villageId, source, author, reviewer, origPop
        );

        // Year-only approved history 2014
        jdbc.update(
                """
                INSERT INTO history_entries (
                    village_id, source_id, entry_type, title, description, event_year,
                    verification_status, created_by, workflow_managed, reviewed_by, reviewed_at
                ) VALUES (?, ?, 'Cultural history', 'قائمة اليونسكو', 'إدراج بتير', 2014,
                          'APPROVED', ?, true, ?, now())
                """,
                villageId, source, author, reviewer
        );

        mvc.perform(get("/api/v1/villages/" + villageId + "/timeline"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.villageId").value(villageId))
                .andExpect(jsonPath("$.totalEvents").value(3))
                .andExpect(jsonPath("$.datedHistoryCount").value(2))
                .andExpect(jsonPath("$.populationClaimCount").value(1))
                .andExpect(jsonPath("$.undatedApprovedHistoryCount").value(1))
                .andExpect(jsonPath("$.events[0].year").value(1949))
                .andExpect(jsonPath("$.events[0].datePrecision").value("EXACT_DATE"))
                .andExpect(jsonPath("$.events[0].recordType").value("HISTORY"))
                .andExpect(jsonPath("$.events[1].year").value(2014))
                .andExpect(jsonPath("$.events[1].datePrecision").value("YEAR_ONLY"))
                .andExpect(jsonPath("$.events[2].year").value(2017))
                .andExpect(jsonPath("$.events[2].recordType").value("POPULATION"))
                .andExpect(jsonPath("$.events[2].populationValue").value(4696))
                .andExpect(content().string(not(containsString("hidden.test"))));
    }

    @Test
    void returnsNotFoundForUnknownOrDemoVillageAndValidatesId() throws Exception {
        long demoId = insertId(
                "INSERT INTO villages (name_ar, name_en) VALUES (?, ?) RETURNING id",
                PublicVillageVisibility.DEMO_NAME_AR, PublicVillageVisibility.DEMO_NAME_EN
        );

        mvc.perform(get("/api/v1/villages/" + Long.MAX_VALUE + "/timeline"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/villages/" + demoId + "/timeline"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/villages/0/timeline"))
                .andExpect(status().isBadRequest());
    }
}
