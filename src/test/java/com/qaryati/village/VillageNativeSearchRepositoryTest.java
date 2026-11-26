package com.qaryati.village;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Native ILIKE search across primary and alternative names, on disposable PostgreSQL. */
@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Import(com.qaryati.PostgresTestConfiguration.class)
class VillageNativeSearchRepositoryTest {
    @Autowired VillageRepository villages;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;

    String token() { return "nq" + UUID.randomUUID().toString().replace("-", "").substring(0, 10); }

    long village(String nameAr, String nameEn) {
        return jdbc.queryForObject("INSERT INTO villages (name_ar, name_en) VALUES (?, ?) RETURNING id",
                Long.class, nameAr, nameEn);
    }

    void alias(long villageId, String name) {
        jdbc.update("INSERT INTO village_names (village_id, name, name_type) VALUES (?, ?, 'alternative')", villageId, name);
    }

    List<VillageNameMatch> suggest(String text, int limit) {
        String escaped = VillageService.likeEscape(text);
        return villages.suggestByAnyName("%" + escaped + "%", escaped + "%", limit);
    }

    @Test
    void matchesPrimaryAndAlternativeNamesCaseInsensitivelyWithoutDuplicates() {
        String t = token();
        long primary = village("قرية " + t, "Primary " + t.toUpperCase());
        long viaAlias = village("قرية بديلة", null);
        alias(viaAlias, "Old " + t);
        alias(viaAlias, "Older " + t);
        alias(primary, "Alias " + t);

        List<VillageNameMatch> result = suggest(t, 10);

        assertEquals(java.util.Set.of(primary, viaAlias),
                result.stream().map(VillageNameMatch::getId).collect(java.util.stream.Collectors.toSet()));
        assertEquals(2, result.size(), "each village appears once even with several matching names");
        VillageNameMatch aliasMatch = result.stream().filter(m -> m.getId() == viaAlias).findFirst().orElseThrow();
        assertTrue(aliasMatch.getAlternative());
        assertTrue(aliasMatch.getMatchedName().endsWith(t));
        VillageNameMatch primaryMatch = result.stream().filter(m -> m.getId() == primary).findFirst().orElseThrow();
        assertFalse(primaryMatch.getAlternative(), "primary names rank before alternatives for the same village");
    }

    @Test
    void prefixMatchesRankFirstAndLimitApplies() {
        String t = token();
        long contains = village("aaa " + t, null);
        long prefix = village(t + " zzz", null);
        List<VillageNameMatch> result = suggest(t, 10);
        assertEquals(List.of(prefix, contains), result.stream().map(VillageNameMatch::getId).toList());
        assertEquals(1, suggest(t, 1).size());
    }

    @Test
    void wildcardsAreLiteral() {
        String t = token();
        long literal = village("100%_" + t, null);
        village("100xx" + t, null);
        assertEquals(List.of(literal), suggest("100%_" + t, 10).stream().map(VillageNameMatch::getId).toList());
        assertTrue(suggest("%" + token(), 10).isEmpty());
    }

    @Test
    void suggestEndpointIsPublicAndValidated() throws Exception {
        String t = token();
        long id = village("قرية " + t, null);
        alias(id, "Alt " + t);
        mvc.perform(get("/api/v1/villages/suggest").param("q", "alt " + t))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].matchedName").value("Alt " + t))
                .andExpect(jsonPath("$[0].alternativeName").value(true));
        mvc.perform(get("/api/v1/villages/suggest").param("q", " ")).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/villages/suggest").param("q", t).param("limit", "21")).andExpect(status().isBadRequest());
    }
}
