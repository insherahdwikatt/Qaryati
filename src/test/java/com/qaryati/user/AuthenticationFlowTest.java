package com.qaryati.user;

import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** All writes go to a disposable database. No mocked users or synthetic CSRF post-processors. */
@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Testcontainers
@Transactional
class AuthenticationFlowTest {
    @Container @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserAccountRepository accounts;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired AccountProvisioner provisioner;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;

    String username;
    String password;
    Role contributor;

    record Client(MockHttpSession session, String header, String token) {}

    @BeforeEach
    void persistAccount() {
        username = "test-" + UUID.randomUUID();
        password = UUID.randomUUID().toString();
        contributor = roles.saveAndFlush(new Role("CONTRIBUTOR"));
        accounts.saveAndFlush(new UserAccount(username, encoder.encode(password), true, Set.of(contributor)));
    }

    Client csrf(MockHttpSession session) throws Exception {
        MockHttpServletRequestBuilder request = get("/api/v1/auth/csrf");
        if (session != null) request.session(session);
        MvcResult result = mvc.perform(request).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store"))).andReturn();
        JsonNode token = mapper.readTree(result.getResponse().getContentAsString());
        return new Client((MockHttpSession) result.getRequest().getSession(false),
                token.get("headerName").asString(), token.get("token").asString());
    }

    MockHttpServletRequestBuilder login(Client client, String name, String secret) {
        return post("/api/v1/auth/login").session(client.session()).header(client.header(), client.token())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).param("username", name).param("password", secret);
    }

    Client loggedIn() throws Exception {
        Client before = csrf(null);
        mvc.perform(login(before, username, password)).andExpect(status().isOk());
        return csrf(before.session());
    }

    @Test
    void realLoginPersistsSessionAndRotatesSessionIdAndCsrf() throws Exception {
        Role verifier = roles.saveAndFlush(new Role("VERIFIER"));
        String multipleRoles = "roles-" + UUID.randomUUID();
        accounts.saveAndFlush(new UserAccount(multipleRoles, encoder.encode(password), true, Set.of(contributor, verifier)));
        Client before = csrf(null);
        String originalId = before.session().getId();
        mvc.perform(login(before, multipleRoles, password)).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(multipleRoles))
                .andExpect(jsonPath("$.roles", contains("CONTRIBUTOR", "VERIFIER")))
                .andExpect(jsonPath("$.password").doesNotExist()).andExpect(jsonPath("$.passwordHash").doesNotExist());
        assertNotEquals(originalId, before.session().getId());
        mvc.perform(get("/api/v1/auth/me").session(before.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(multipleRoles))
                .andExpect(jsonPath("$.roles", contains("CONTRIBUTOR", "VERIFIER")))
                .andExpect(content().string(not(containsString(password))))
                .andExpect(content().string(not(containsString("$2"))));
        // Authentication clears the old token; the client must fetch a fresh one.
        mvc.perform(post("/api/v1/auth/logout").session(before.session()).header(before.header(), before.token()))
                .andExpect(status().isForbidden());
    }

    @Test
    void wrongUnknownAndDisabledAccountsHaveIdenticalGenericFailures() throws Exception {
        String disabled = "disabled-" + UUID.randomUUID();
        accounts.saveAndFlush(new UserAccount(disabled, encoder.encode(password), false, Set.of(contributor)));
        String wrong = invalidCredentials(username, UUID.randomUUID().toString());
        assertEquals(wrong, invalidCredentials("unknown-" + UUID.randomUUID(), password));
        assertEquals(wrong, invalidCredentials(disabled, password));
    }

    String invalidCredentials(String name, String secret) throws Exception {
        Client client = csrf(null);
        MvcResult result = mvc.perform(login(client, name, secret)).andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.detail").value("Invalid credentials."))
                .andExpect(jsonPath("$.instance").value("/api/v1/auth/login"))
                .andExpect(content().string(not(containsString(secret)))).andReturn();
        mvc.perform(get("/api/v1/auth/me").session(client.session())).andExpect(status().isUnauthorized());
        return result.getResponse().getContentAsString();
    }

    @Test
    void missingHashCannotAuthenticate() throws Exception {
        String missing = "missing-" + UUID.randomUUID();
        accounts.saveAndFlush(new UserAccount(missing, null, true, Set.of(contributor)));
        invalidCredentials(missing, password);
    }

    @Test
    void nullLegacyStatusCannotAuthenticate() throws Exception {
        jdbc.update("update users set enabled = null where username = ?", username);
        // The persisted entity must be reloaded rather than using the first-level fixture cache.
        entityManager.clear();
        invalidCredentials(username, password);
    }

    @Autowired jakarta.persistence.EntityManager entityManager;

    @Test
    void anonymousMeIsProblemDetailWithoutRedirectOrBasicChallenge() throws Exception {
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.instance").value("/api/v1/auth/me"))
                .andExpect(header().doesNotExist("Location")).andExpect(header().doesNotExist("WWW-Authenticate"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "x"})
    void missingOrBlankInputsAreValidated(String value) throws Exception {
        Client client = csrf(null);
        mvc.perform(login(client, value.equals("x") ? username : value, ""))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").isArray())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void passwordLimitUsesUtf8BytesAndDoesNotTruncate() throws Exception {
        Client client = csrf(null);
        mvc.perform(login(client, username, "é".repeat(37))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("password"));
        mvc.perform(login(client, username, "a".repeat(73))).andExpect(status().isBadRequest());
        String limitUser = "limit-" + UUID.randomUUID();
        String limitPassword = "é".repeat(36);
        provisioner.provision(limitUser, limitPassword, "CONTRIBUTOR");
        mvc.perform(login(client, limitUser, limitPassword)).andExpect(status().isOk());
    }

    @Test
    void roleInjectionIsRejectedWithoutChangingPersistedRoles() throws Exception {
        Client client = csrf(null);
        mvc.perform(login(client, username, password).param("roles", "ADMINISTRATOR"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors[0].field").value("request"));
        assertEquals(Set.of("CONTRIBUTOR"), accounts.findByUsername(username).orElseThrow()
                .getRoles().stream().map(Role::getName).collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void loginRequiresCsrfAndAcceptsOnlyFormBody() throws Exception {
        mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", username).param("password", password))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        Client client = csrf(null);
        mvc.perform(post("/api/v1/auth/login").session(client.session()).header(client.header(), client.token())
                .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(header().string("Accept", MediaType.APPLICATION_FORM_URLENCODED_VALUE));
    }

    @Test
    void duplicateParametersAndQueryCredentialsAreRejected() throws Exception {
        Client client = csrf(null);
        mvc.perform(login(client, username, password).param("username", "other"))
                .andExpect(status().isBadRequest());
        mvc.perform(login(client, username, password).queryParam("unused", "value"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void logoutRequiresFreshCsrfAndInvalidatesSession() throws Exception {
        Client client = loggedIn();
        mvc.perform(post("/api/v1/auth/logout").session(client.session()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403));
        mvc.perform(post("/api/v1/auth/logout").session(client.session()).header(client.header(), client.token()))
                .andExpect(status().isNoContent()).andExpect(header().string("Set-Cookie", containsString("Max-Age=0")));
        assertTrue(client.session().isInvalid());
        mvc.perform(get("/api/v1/auth/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void provisioningHashesAndIsIdempotentWithoutElevatingExistingAccount() {
        String local = "local-" + UUID.randomUUID();
        provisioner.provision(local, password, "CONTRIBUTOR");
        UserAccount account = accounts.findByUsername(local).orElseThrow();
        String hash = account.getPasswordHash();
        assertNotEquals(password, hash);
        assertTrue(encoder.matches(password, hash));
        assertFalse(account.toString().contains(hash));
        long count = accounts.count();
        provisioner.provision(local, UUID.randomUUID().toString(), "ADMINISTRATOR");
        assertEquals(count, accounts.count());
        UserAccount unchanged = accounts.findByUsername(local).orElseThrow();
        assertEquals(hash, unchanged.getPasswordHash());
        assertEquals(Set.of("CONTRIBUTOR"), unchanged.getRoles().stream().map(Role::getName)
                .collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void provisioningRejectsUnknownRolesAndUnsupportedPasswordsBeforeWriting() {
        long count = accounts.count();
        assertThrows(IllegalStateException.class, () -> provisioner.provision("other", password, "ROOT"));
        assertThrows(IllegalStateException.class, () -> provisioner.provision("other", "é".repeat(37), "CONTRIBUTOR"));
        assertEquals(count, accounts.count());
    }

    @Test
    void provisioningNeverEnablesAnExistingDisabledAccount() {
        String disabled = "disabled-" + UUID.randomUUID();
        accounts.saveAndFlush(new UserAccount(disabled, encoder.encode(password), false, Set.of(contributor)));
        provisioner.provision(disabled, UUID.randomUUID().toString(), "ADMINISTRATOR");
        UserAccount unchanged = accounts.findByUsername(disabled).orElseThrow();
        assertFalse(unchanged.isEnabled());
        assertEquals(Set.of("CONTRIBUTOR"), unchanged.getRoles().stream().map(Role::getName)
                .collect(java.util.stream.Collectors.toSet()));
    }

    @Test
    void noPublicRegistrationAndCollectionsRemainPublic() throws Exception {
        mvc.perform(get("/api/v1/governorates")).andExpect(status().isOk()).andExpect(content().json("[]"));
        mvc.perform(get("/api/v1/villages")).andExpect(status().isOk()).andExpect(content().json("[]"));
        Client client = loggedIn();
        mvc.perform(post("/api/v1/auth/register").session(client.session()).header(client.header(), client.token()))
                .andExpect(status().isNotFound());
    }
}
