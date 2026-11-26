package com.qaryati.config;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

import com.qaryati.user.Role;
import com.qaryati.user.RoleRepository;
import com.qaryati.user.UserAccount;
import com.qaryati.user.UserAccountRepository;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** The test profile disables caching; this class turns Caffeine back on to verify hits and eviction. */
@SpringBootTest(properties = "spring.cache.type=caffeine")
@AutoConfigureMockMvc
@Import(com.qaryati.PostgresTestConfiguration.class)
class CachingTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired CacheManager caches;
    @Autowired RoleRepository roles;
    @Autowired UserAccountRepository accounts;
    @Autowired PasswordEncoder encoder;

    record Client(MockHttpSession session, String header, String token) {}

    Client csrf(MockHttpSession session) throws Exception {
        var request = get("/api/v1/auth/csrf");
        if (session != null) request.session(session);
        MvcResult result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        return new Client((MockHttpSession) result.getRequest().getSession(false),
                body.get("headerName").asString(), body.get("token").asString());
    }

    Client admin() throws Exception {
        Role role = roles.findByName("ADMINISTRATOR").orElseGet(() -> roles.saveAndFlush(new Role("ADMINISTRATOR")));
        String username = "synthetic-" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(username, encoder.encode(password), true, Set.of(role)));
        Client anonymous = csrf(null);
        mvc.perform(post("/api/v1/auth/login").session(anonymous.session()).header(anonymous.header(), anonymous.token())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).param("username", username).param("password", password))
                .andExpect(status().isOk());
        return csrf(anonymous.session());
    }

    @Test
    void caffeineBacksTheNamedCaches() {
        assertInstanceOf(CaffeineCacheManager.class, caches);
        assertNotNull(caches.getCache(CacheConfig.GOVERNORATES));
        assertNotNull(caches.getCache(CacheConfig.VILLAGE_DETAILS));
    }

    @Test
    void villageDetailsAreCachedAndEvictedByApiWrites() throws Exception {
        long id = jdbc.queryForObject("INSERT INTO villages (name_ar) VALUES ('قرية اصطناعية مخزنة') RETURNING id", Long.class);
        mvc.perform(get("/api/v1/villages/{id}", id)).andExpect(jsonPath("$.nameAr").value("قرية اصطناعية مخزنة"));

        // A change behind the application's back is not visible while the entry is cached...
        jdbc.update("UPDATE villages SET name_en = 'changed directly' WHERE id = ?", id);
        mvc.perform(get("/api/v1/villages/{id}", id)).andExpect(jsonPath("$.nameEn").doesNotExist());

        // ...but an API replacement evicts it.
        Client admin = admin();
        mvc.perform(put("/api/v1/villages/{id}", id).session(admin.session()).header(admin.header(), admin.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nameAr\":\"قرية اصطناعية محدثة\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/villages/{id}", id)).andExpect(jsonPath("$.nameAr").value("قرية اصطناعية محدثة"));

        mvc.perform(delete("/api/v1/villages/{id}", id).session(admin.session()).header(admin.header(), admin.token()))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/villages/{id}", id)).andExpect(status().isNotFound());
    }

    @Test
    void missingVillagesAreNotCached() throws Exception {
        mvc.perform(get("/api/v1/villages/{id}", Long.MAX_VALUE)).andExpect(status().isNotFound());
        assertNull(caches.getCache(CacheConfig.VILLAGE_DETAILS).get(Long.MAX_VALUE));
    }

    @Test
    void governoratesAreCachedUntilEvicted() throws Exception {
        caches.getCache(CacheConfig.GOVERNORATES).clear();
        String before = mvc.perform(get("/api/v1/governorates")).andReturn().getResponse().getContentAsString();
        String name = "synthetic-" + UUID.randomUUID();
        jdbc.update("INSERT INTO governorates (name_ar, name_en) VALUES ('محافظة اصطناعية', ?)", name);
        mvc.perform(get("/api/v1/governorates")).andExpect(content().string(before));
        caches.getCache(CacheConfig.GOVERNORATES).clear();
        mvc.perform(get("/api/v1/governorates")).andExpect(content().string(org.hamcrest.Matchers.containsString(name)));
    }
}
