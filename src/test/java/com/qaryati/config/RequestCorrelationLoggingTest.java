package com.qaryati.config;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.qaryati.user.Role;
import com.qaryati.user.RoleRepository;
import com.qaryati.user.UserAccount;
import com.qaryati.user.UserAccountRepository;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc
@Import(com.qaryati.PostgresTestConfiguration.class)
@ExtendWith(OutputCaptureExtension.class)
class RequestCorrelationLoggingTest {
    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired RoleRepository roles;
    @Autowired UserAccountRepository accounts;
    @Autowired PasswordEncoder encoder;

    @Test
    void wellFormedClientIdIsEchoedAndAppearsInLogs(CapturedOutput output) throws Exception {
        String id = "client-" + UUID.randomUUID();
        mvc.perform(get("/api/v1/villages").header("X-Request-Id", id))
                .andExpect(status().isOk()).andExpect(header().string("X-Request-Id", id));
        assertTrue(output.getOut().contains("[" + id + "]"), "log lines carry the MDC request id");
        assertTrue(output.getOut().contains("GET /api/v1/villages -> 200"));
    }

    @Test
    void malformedOrMissingIdsAreReplacedWithAGeneratedUuid() throws Exception {
        mvc.perform(get("/api/v1/villages").header("X-Request-Id", "bad id\r\ninjected"))
                .andExpect(header().string("X-Request-Id", matchesPattern(UUID_PATTERN)));
        mvc.perform(get("/api/v1/villages").header("X-Request-Id", "x".repeat(65)))
                .andExpect(header().string("X-Request-Id", matchesPattern(UUID_PATTERN)));
        mvc.perform(get("/api/v1/villages"))
                .andExpect(header().string("X-Request-Id", matchesPattern(UUID_PATTERN)));
    }

    @Test
    void problemDetailsIncludeTheRequestIdFromMvcAndSecurityFilters() throws Exception {
        mvc.perform(get("/api/v1/villages/0").header("X-Request-Id", "req-400"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.requestId").value("req-400"));
        mvc.perform(get("/api/v1/auth/me").header("X-Request-Id", "req-401"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.requestId").value("req-401"));
    }

    @Test
    void passwordsTokensCookiesAndQueryValuesAreNeverLogged(CapturedOutput output) throws Exception {
        String username = "synthetic-" + UUID.randomUUID();
        String password = "pw-" + UUID.randomUUID();
        Role role = roles.findByName("CONTRIBUTOR").orElseGet(() -> roles.saveAndFlush(new Role("CONTRIBUTOR")));
        accounts.saveAndFlush(new UserAccount(username, encoder.encode(password), true, Set.of(role)));

        MvcResult csrf = mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        JsonNode token = mapper.readTree(csrf.getResponse().getContentAsString());
        MockHttpSession session = (MockHttpSession) csrf.getRequest().getSession(false);
        String tokenValue = token.get("token").asString();

        mvc.perform(post("/api/v1/auth/login").session(session).header(token.get("headerName").asString(), tokenValue)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", username).param("password", password)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/login").session(session).header(token.get("headerName").asString(), tokenValue)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", username).param("password", password + "-wrong"));
        String secretQuery = "query-" + UUID.randomUUID();
        mvc.perform(get("/api/v1/villages/search").param("q", secretQuery)).andExpect(status().isOk());

        String logs = output.getAll();
        assertTrue(logs.contains("POST /api/v1/auth/login -> 200"), "the login request itself is logged");
        assertFalse(logs.contains(password), "passwords must never be logged");
        assertFalse(logs.contains(tokenValue), "CSRF tokens must never be logged");
        assertFalse(logs.contains("JSESSIONID"), "cookies must never be logged");
        assertFalse(logs.contains(secretQuery), "query strings are excluded from access logs");
    }
}
