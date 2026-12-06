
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

import static org.springframework.security.test.web.servlet.request
        .SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request
        .MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result
        .MockMvcResultMatchers.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Transactional
class DataQualityReportIntegrationTest {

    private static final String PATH =
            "/api/v1/admin/data-quality/report";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void anonymousUserCannotAccessReport() throws Exception {

        mvc.perform(get(PATH))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void contributorCannotAccessReport() throws Exception {

        mvc.perform(get(PATH)
                        .with(user("contributor")
                                .roles("CONTRIBUTOR")))
                .andExpect(status().isForbidden());
    }

    @Test
    void administratorCanAccessReport() throws Exception {

        mvc.perform(get(PATH)
                        .with(user("admin")
                                .roles("ADMINISTRATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVillages").isNumber())
                .andExpect(jsonPath("$.averageCoverage").isNumber())
                .andExpect(jsonPath("$.categoryGaps.length()")
                        .value(6))
                .andExpect(jsonPath("$.villages").isArray());
    }

    @Test
    void reportShouldCalculateCoverageAndExcludeDemoVillage()
            throws Exception {

        Long villageId = jdbc.queryForObject(
                """
                INSERT INTO villages (
                    name_ar, latitude, longitude
                )
                VALUES (?, 32.22, 35.26)
                RETURNING id
                """,
                Long.class,
                "Quality test " + UUID.randomUUID()
        );

        Long demoId = jdbc.queryForObject(
                """
                INSERT INTO villages (name_ar, name_en)
                VALUES (?, ?) RETURNING id
                """,
                Long.class,
                PublicVillageVisibility.DEMO_NAME_AR,
                PublicVillageVisibility.DEMO_NAME_EN
        );

        mvc.perform(get(PATH)
                        .with(user("admin")
                                .roles("ADMINISTRATOR")))
                .andExpect(status().isOk())
                .andExpect(jsonPath(
                        "$.villages[?(@.villageId == "
                                + villageId + ")]"
                                + ".coveragePercentage"
                ).value(17))
                .andExpect(jsonPath(
                        "$.villages[?(@.villageId == "
                                + demoId + ")]"
                ).isEmpty());
    }
}
