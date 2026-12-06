package com.qaryati.village;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Import(com.qaryati.PostgresTestConfiguration.class)
@Transactional
class PublicVillageVisibilityTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    long id(String sql, Object... args) { return jdbc.queryForObject(sql, Long.class, args); }
    long village(long governorate, String ar, String en) {
        return id("INSERT INTO villages (governorate_id,name_ar,name_en) VALUES (?,?,?) RETURNING id", governorate, ar, en);
    }

    @Test void excludesOnlyTheDemoPairBeforePagingSuggestionsAndPopulationAggregation() throws Exception {
        String tag = UUID.randomUUID().toString();
        long gov = id("INSERT INTO governorates (name_ar) VALUES (?) RETURNING id", tag);
        // Two generated IDs prove that exclusion follows the identity, not a numeric ID.
        long demo = village(gov, PublicVillageVisibility.DEMO_NAME_AR, PublicVillageVisibility.DEMO_NAME_EN);
        long anotherDemo = village(gov, PublicVillageVisibility.DEMO_NAME_AR, PublicVillageVisibility.DEMO_NAME_EN);
        long real = village(gov, PublicVillageVisibility.DEMO_NAME_AR, "Real village");
        village(gov, "قرية حقيقية P7-DEMO", PublicVillageVisibility.DEMO_NAME_EN);
        village(gov, "قرية حقيقية", null);
        jdbc.update("INSERT INTO village_names (village_id,name,name_type) VALUES (?,?,'alternative')", demo, tag);
        long author = id("INSERT INTO users (username,enabled) VALUES (?,true) RETURNING id", "author-"+tag);
        long reviewer = id("INSERT INTO users (username,enabled) VALUES (?,true) RETURNING id", "reviewer-"+tag);
        long source = id("INSERT INTO sources (title) VALUES (?) RETURNING id", tag);
        for (long village : new long[]{real, demo, anotherDemo}) {
            jdbc.update("""
                    INSERT INTO population_records (village_id,source_id,population_value,reference_year,
                        verification_status,created_by,workflow_managed,comparison_context,reviewed_by,reviewed_at)
                    VALUES (?,?,?,2020,'APPROVED',?,true,'test locality',?,now())
                    """, village, source, village == real ? 10 : 1000000, author, reviewer);
        }
        String before = jdbc.queryForObject("SELECT md5(row_to_json(v)::text) FROM villages v WHERE id=?", String.class, demo);
        long count = jdbc.queryForObject("SELECT count(*) FROM villages", Long.class);
        mvc.perform(get("/api/v1/villages").param("size","100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(count-2))
                .andExpect(jsonPath("$.content[?(@.id == " + demo + ")]").isEmpty())
                .andExpect(jsonPath("$.content[?(@.id == " + anotherDemo + ")]").isEmpty());
        mvc.perform(get("/api/v1/villages/search").param("governorateId", ""+gov).param("size","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(3));
        mvc.perform(get("/api/v1/villages/search").param("q",tag))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/villages/suggest").param("q",tag))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/v1/villages/suggest").param("q","P7-DEMO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == " + demo + ")]").isEmpty())
                .andExpect(jsonPath("$[?(@.id == " + real + ")]").isNotEmpty());
        mvc.perform(get("/api/v1/population-summaries/governorates"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.governorateId == " + gov + ")].villageCount").value(3))
                .andExpect(jsonPath("$[?(@.governorateId == " + gov + ")].latestPopulationLow").value(10));
        mvc.perform(get("/api/v1/villages/"+demo)).andExpect(status().isOk());
        assertEquals(before, jdbc.queryForObject("SELECT md5(row_to_json(v)::text) FROM villages v WHERE id=?", String.class, demo));
        assertEquals(2, jdbc.queryForObject("SELECT count(*) FROM population_records WHERE village_id IN (?,?)", Integer.class, demo, anotherDemo));
    }
}
