package com.qaryati.population;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Native aggregate over approved population evidence, on disposable PostgreSQL. */
@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Import(com.qaryati.PostgresTestConfiguration.class)
class PopulationSummaryRepositoryTest {
    @Autowired PopulationRepository records;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    String tag() { return "synthetic-" + UUID.randomUUID(); }

    long id(String sql, Object... args) { return jdbc.queryForObject(sql, Long.class, args); }

    long user() { return id("INSERT INTO users (username, enabled) VALUES (?, TRUE) RETURNING id", tag()); }

    long claim(long village, long source, long author, Long reviewer, String status, int year, long value,
            String context, Long supersedes) {
        int revision = supersedes == null ? 0 : 1;
        return id("""
                INSERT INTO population_records (village_id, source_id, population_value, reference_year,
                    verification_status, created_by, workflow_managed, comparison_context,
                    reviewed_by, reviewed_at, decision_reason, revision, supersedes_id)
                VALUES (?, ?, ?, ?, ?, ?, TRUE, ?, CAST(? AS BIGINT), CASE WHEN CAST(? AS BIGINT) IS NULL THEN NULL ELSE now() END,
                    CASE WHEN CAST(? AS VARCHAR) = 'REJECTED' THEN 'synthetic reason' END, ?, CAST(? AS BIGINT)) RETURNING id""",
                village, source, value, year, status, author, context, reviewer, reviewer, status, revision, supersedes);
    }

    GovernoratePopulationSummary row(long governorate) {
        return records.summarizeByGovernorate().stream()
                .filter(r -> r.getGovernorateId() == governorate).findFirst().orElseThrow();
    }

    @Test
    void summarizesLatestApprovedEvidenceAndReportsCompetingClaimsAsARange() {
        long author = user(), reviewer = user();
        long sourceA = id("INSERT INTO sources (title) VALUES (?) RETURNING id", tag());
        long sourceB = id("INSERT INTO sources (title) VALUES (?) RETURNING id", tag());
        long gov = id("INSERT INTO governorates (name_ar, name_en) VALUES ('محافظة اصطناعية', ?) RETURNING id", tag());
        long v1 = id("INSERT INTO villages (name_ar, governorate_id) VALUES (?, ?) RETURNING id", tag(), gov);
        long v2 = id("INSERT INTO villages (name_ar, governorate_id) VALUES (?, ?) RETURNING id", tag(), gov);
        long v3 = id("INSERT INTO villages (name_ar, governorate_id) VALUES (?, ?) RETURNING id", tag(), gov);
        id("INSERT INTO villages (name_ar, governorate_id) VALUES (?, ?) RETURNING id", tag(), gov); // no data

        // v1: older approved year is ignored; the corrected 2010 claim replaces its approved original.
        claim(v1, sourceA, author, reviewer, "APPROVED", 2000, 500, "ctx", null);
        long original = claim(v1, sourceA, author, reviewer, "APPROVED", 2010, 900, "ctx", null);
        claim(v1, sourceA, author, reviewer, "APPROVED", 2010, 1000, "ctx", original);
        // v2: two approved sources disagree for 2015 -> range 200..260; pending/rejected newer data is ignored.
        claim(v2, sourceA, author, reviewer, "APPROVED", 2015, 200, "ctx", null);
        claim(v2, sourceB, author, reviewer, "APPROVED", 2015, 260, "ctx", null);
        claim(v2, sourceA, author, null, "PENDING", 2020, 9999, "ctx", null);
        claim(v2, sourceB, author, reviewer, "REJECTED", 2021, 8888, "ctx", null);
        // v3: only legacy (unmanaged) evidence -> excluded.
        jdbc.update("""
                INSERT INTO population_records (village_id, source_id, population_value, reference_year,
                    verification_status, workflow_managed) VALUES (?, ?, 77, 2019, 'LEGACY_UNREVIEWED', FALSE)""",
                v3, sourceA);

        GovernoratePopulationSummary summary = row(gov);
        assertEquals(4, summary.getVillageCount());
        assertEquals(2, summary.getVillagesWithApprovedPopulation());
        assertEquals(1, summary.getVillagesWithCompetingClaims());
        assertEquals(new BigDecimal("1200"), summary.getLatestPopulationLow());
        assertEquals(new BigDecimal("1260"), summary.getLatestPopulationHigh());
        assertEquals(2010, summary.getEarliestReferenceYear());
        assertEquals(2015, summary.getLatestReferenceYear());
    }

    @Test
    void governorateWithoutVillagesOrEvidenceHasZeroTotals() throws Exception {
        long gov = id("INSERT INTO governorates (name_ar) VALUES ('محافظة اصطناعية فارغة') RETURNING id");
        GovernoratePopulationSummary summary = row(gov);
        assertEquals(0, summary.getVillageCount());
        assertEquals(0, summary.getVillagesWithApprovedPopulation());
        assertEquals(0, summary.getLatestPopulationLow().signum());
        assertNull(summary.getLatestReferenceYear());

        mvc.perform(get("/api/v1/population-summaries/governorates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.governorateId == " + gov + ")].villageCount").value(0));
    }
}
