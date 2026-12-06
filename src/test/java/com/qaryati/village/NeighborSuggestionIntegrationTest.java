package com.qaryati.village;

import com.qaryati.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Import(PostgresTestConfiguration.class)
@Transactional
class NeighborSuggestionIntegrationTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcTemplate jdbc;

    private long insertId(String sql, Object... args) {
        return jdbc.queryForObject(sql, Long.class, args);
    }

    @Test
    void distinguishesAutomatedSuggestionsFromDocumentedNeighborsWithoutMutatingDb() throws Exception {
        long target = insertId(
                "INSERT INTO villages (name_ar, name_en, latitude, longitude) VALUES (?, ?, ?, ?) RETURNING id",
                "بتير جوار", "Battir N", new BigDecimal("31.7195"), new BigDecimal("35.1410")
        );
        long documented = insertId(
                "INSERT INTO villages (name_ar, name_en, latitude, longitude) VALUES (?, ?, ?, ?) RETURNING id",
                "حوسان جوار", "Husan N", new BigDecimal("31.7100"), new BigDecimal("35.1340")
        );
        long undocumentedClose = insertId(
                "INSERT INTO villages (name_ar, name_en, latitude, longitude) VALUES (?, ?, ?, ?) RETURNING id",
                "الولجة جوار", "Walaja N", new BigDecimal("31.7305"), new BigDecimal("35.1636")
        );
        long farAway = insertId(
                "INSERT INTO villages (name_ar, name_en, latitude, longitude) VALUES (?, ?, ?, ?) RETURNING id",
                "سبسطية بعيدة", "Far Sebastia", new BigDecimal("32.2760"), new BigDecimal("35.1970")
        );
        long demoId = insertId(
                "INSERT INTO villages (name_ar, name_en, latitude, longitude) VALUES (?, ?, ?, ?) RETURNING id",
                PublicVillageVisibility.DEMO_NAME_AR, PublicVillageVisibility.DEMO_NAME_EN,
                new BigDecimal("31.7196"), new BigDecimal("35.1411")
        );

        jdbc.update(
                "INSERT INTO village_neighbors (village_id, neighbor_village_id) VALUES (?, ?)",
                target, documented
        );

        Integer beforeNeighborCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM village_neighbors WHERE village_id = ?", Integer.class, target
        );

        mvc.perform(get("/api/v1/villages/" + target + "/neighbors/suggestions")
                        .param("limit", "5")
                        .param("maxDistanceKm", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasTargetCoordinates").value(true))
                .andExpect(jsonPath("$.suggestionBasis").value("HAVERSINE_COORDINATE_DISTANCE"))
                .andExpect(jsonPath("$.suggestions.length()").value(2))
                .andExpect(jsonPath("$.suggestions[0].villageId").value(documented))
                .andExpect(jsonPath("$.suggestions[0].alreadyDocumentedNeighbor").value(true))
                .andExpect(jsonPath("$.suggestions[0].classification").value("DOCUMENTED_NEIGHBOR"))
                .andExpect(jsonPath("$.suggestions[1].villageId").value(undocumentedClose))
                .andExpect(jsonPath("$.suggestions[1].alreadyDocumentedNeighbor").value(false))
                .andExpect(jsonPath("$.suggestions[1].classification").value("GEOGRAPHIC_SUGGESTION"))
                .andExpect(jsonPath("$.suggestions[*].villageId", not(hasItem((int) target))))
                .andExpect(jsonPath("$.suggestions[*].villageId", not(hasItem((int) farAway))))
                .andExpect(jsonPath("$.suggestions[*].villageId", not(hasItem((int) demoId))));

        Integer afterNeighborCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM village_neighbors WHERE village_id = ?", Integer.class, target
        );
        assertEquals(beforeNeighborCount, afterNeighborCount);
    }

    @Test
    void handlesMissingTargetCoordinatesAndValidatesParameters() throws Exception {
        long noCoords = insertId("INSERT INTO villages (name_ar) VALUES (?) RETURNING id", "قرية بلا إحداثيات");

        mvc.perform(get("/api/v1/villages/" + noCoords + "/neighbors/suggestions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasTargetCoordinates").value(false))
                .andExpect(jsonPath("$.suggestions").isEmpty());

        mvc.perform(get("/api/v1/villages/" + noCoords + "/neighbors/suggestions").param("limit", "0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/villages/" + noCoords + "/neighbors/suggestions").param("maxDistanceKm", "0"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/villages/" + Long.MAX_VALUE + "/neighbors/suggestions"))
                .andExpect(status().isNotFound());
    }
}
