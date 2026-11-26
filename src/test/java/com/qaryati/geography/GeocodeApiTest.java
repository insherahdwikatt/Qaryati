package com.qaryati.geography;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.qaryati.shared.ServiceUnavailableException;
import com.qaryati.user.Role;
import com.qaryati.user.RoleRepository;
import com.qaryati.user.UserAccount;
import com.qaryati.user.UserAccountRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** HTTP contract of the geocode endpoints with a mocked provider (no traffic to OpenStreetMap). */
@SpringBootTest
@AutoConfigureMockMvc
@Import(com.qaryati.PostgresTestConfiguration.class)
class GeocodeApiTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired JdbcTemplate jdbc;
    @Autowired RoleRepository roles;
    @Autowired UserAccountRepository accounts;
    @Autowired PasswordEncoder encoder;
    @MockitoBean GeocodingProvider provider;

    record Client(MockHttpSession session, String header, String token) {}

    long villageId;

    @BeforeEach
    void setUp() {
        when(provider.name()).thenReturn("nominatim");
        villageId = jdbc.queryForObject("INSERT INTO villages (name_ar) VALUES (?) RETURNING id", Long.class,
                "قرية اصطناعية " + UUID.randomUUID());
    }

    Client csrf(MockHttpSession session) throws Exception {
        var request = get("/api/v1/auth/csrf");
        if (session != null) request.session(session);
        MvcResult result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        return new Client((MockHttpSession) result.getRequest().getSession(false),
                body.get("headerName").asString(), body.get("token").asString());
    }

    Client login(String roleName) throws Exception {
        Role role = roles.findByName(roleName).orElseGet(() -> roles.saveAndFlush(new Role(roleName)));
        String username = "synthetic-" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(username, encoder.encode(password), true, Set.of(role)));
        Client anonymous = csrf(null);
        mvc.perform(post("/api/v1/auth/login").session(anonymous.session()).header(anonymous.header(), anonymous.token())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).param("username", username).param("password", password))
                .andExpect(status().isOk());
        return csrf(anonymous.session());
    }

    MockHttpServletRequestBuilder as(Client client, MockHttpServletRequestBuilder request) {
        return request.session(client.session()).header(client.header(), client.token());
    }

    void offer(String placeId) {
        when(provider.search(anyString(), anyInt())).thenReturn(List.of(new GeocodingCandidate(placeId,
                "Synthetic place", new BigDecimal("32.2211"), new BigDecimal("35.2544"), "place", "village", 0.4)));
    }

    @Test
    void onlyAdministratorsCanRequestSuggestions() throws Exception {
        offer("501");
        mvc.perform(get("/api/v1/villages/{id}/geocode", villageId)).andExpect(status().isUnauthorized());
        Client contributor = login("CONTRIBUTOR");
        mvc.perform(as(contributor, get("/api/v1/villages/{id}/geocode", villageId))).andExpect(status().isForbidden());
        Client admin = login("ADMINISTRATOR");
        mvc.perform(as(admin, get("/api/v1/villages/{id}/geocode", villageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.provider").value("nominatim"))
                .andExpect(jsonPath("$.suggestions[0].placeId").value("501"))
                .andExpect(jsonPath("$.suggestions[0].latitude").value(32.2211));
        mvc.perform(as(admin, get("/api/v1/villages/{id}/geocode", Long.MAX_VALUE))).andExpect(status().isNotFound());
    }

    @Test
    void providerFailureIsA503ProblemDetailNotACrash() throws Exception {
        when(provider.search(anyString(), anyInt()))
                .thenThrow(new ServiceUnavailableException("The geocoding provider is temporarily unavailable."));
        Client admin = login("ADMINISTRATOR");
        mvc.perform(as(admin, get("/api/v1/villages/{id}/geocode", villageId)).header("X-Request-Id", "geo-503"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(header().string("Retry-After", "30"))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.detail").value("The geocoding provider is temporarily unavailable."))
                .andExpect(jsonPath("$.requestId").value("geo-503"));
        // The application keeps serving other requests.
        mvc.perform(get("/api/v1/villages/{id}", villageId)).andExpect(status().isOk());
    }

    @Test
    void administratorAppliesAnOfferedSuggestionWithAnAuditRecord() throws Exception {
        offer("777");
        Client admin = login("ADMINISTRATOR");
        mvc.perform(as(admin, post("/api/v1/villages/{id}/geocode/apply", villageId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"placeId\":\"777\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.latitude").value(32.2211))
                .andExpect(jsonPath("$.longitude").value(35.2544));
        mvc.perform(get("/api/v1/villages/{id}", villageId)).andExpect(jsonPath("$.latitude").value(32.2211));

        String summary = jdbc.queryForObject("""
                SELECT change_summary FROM audit_logs WHERE entity_type = 'VILLAGE' AND entity_id = ? AND action = 'UPDATE'
                ORDER BY id DESC LIMIT 1""", String.class, villageId);
        assertTrue(summary.contains("nominatim:777"), summary);
        assertTrue(summary.contains("latitude") && summary.contains("longitude"), summary);

        // Re-applying the same coordinates is a no-op without another audit record.
        mvc.perform(as(admin, post("/api/v1/villages/{id}/geocode/apply", villageId))
                .contentType(MediaType.APPLICATION_JSON).content("{\"placeId\":\"777\"}")).andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_type = 'VILLAGE' AND entity_id = ? AND action = 'UPDATE'",
                Integer.class, villageId));
    }

    @Test
    void applyValidatesTheSelectionAndRequiresCsrfAndRole() throws Exception {
        offer("777");
        Client admin = login("ADMINISTRATOR");
        mvc.perform(as(admin, post("/api/v1/villages/{id}/geocode/apply", villageId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"placeId\":\"other\"}"))
                .andExpect(status().isConflict());
        mvc.perform(as(admin, post("/api/v1/villages/{id}/geocode/apply", villageId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"placeId\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(as(admin, post("/api/v1/villages/{id}/geocode/apply", villageId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"placeId\":\"777\",\"latitude\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/villages/{id}/geocode/apply", villageId).session(admin.session())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"placeId\":\"777\"}"))
                .andExpect(status().isForbidden());
        Client contributor = login("CONTRIBUTOR");
        mvc.perform(as(contributor, post("/api/v1/villages/{id}/geocode/apply", villageId))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"placeId\":\"777\"}"))
                .andExpect(status().isForbidden());
        Integer audits = jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_type = 'VILLAGE' AND entity_id = ?",
                Integer.class, villageId);
        assertEquals(0, audits);
    }
}
