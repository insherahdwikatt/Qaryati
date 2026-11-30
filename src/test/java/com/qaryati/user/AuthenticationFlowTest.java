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
import org.springframework.context.annotation.Import;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import com.qaryati.config.RoleAuthorizationProbe;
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
@Import(AuthenticationFlowTest.ProbeConfiguration.class)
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
    @Autowired RoleAuthorizationProbe probe;

    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false)
    static class ProbeConfiguration {
        @org.springframework.context.annotation.Bean
        RoleAuthorizationProbe roleProbe() { return new RoleAuthorizationProbe(); }
    }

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
        // Only the per-request correlation ID may differ between otherwise identical failures.
        return result.getResponse().getContentAsString().replaceAll("\"requestId\":\"[^\"]*\"", "\"requestId\":\"*\"");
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
void collectionsRemainPublicAndRegistrationRequiresJson()
        throws Exception {

    mvc.perform(get("/api/v1/governorates"))
            .andExpect(status().isOk())
            .andExpect(content().json("[]"));

    mvc.perform(get("/api/v1/villages"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content").isEmpty())
            .andExpect(jsonPath("$.totalElements").value(0));

    Client client = loggedIn();

    mvc.perform(post("/api/v1/auth/register")
            .session(client.session())
            .header(client.header(), client.token()))
            .andExpect(status().isUnsupportedMediaType());
}


    Client loginWithRoles(String... names) throws Exception {
        Set<Role> persistedRoles = new java.util.HashSet<>();
        for (String name : names) {
            persistedRoles.add(roles.findByName(name).orElseGet(() -> roles.saveAndFlush(new Role(name))));
        }
        String name = "policy-" + UUID.randomUUID();
        accounts.saveAndFlush(new UserAccount(name, encoder.encode(password), true, persistedRoles));
        Client client = csrf(null);
        mvc.perform(login(client, name, password)).andExpect(status().isOk());
        return csrf(client.session());
    }

    void withSessionAuthorities(Client client, Runnable checks) {
        SecurityContext previous = SecurityContextHolder.getContext();
        try {
            SecurityContext actual = (SecurityContext) client.session().getAttribute(
                    HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
            assertNotNull(actual);
            SecurityContextHolder.setContext(actual);
            checks.run();
        } finally {
            SecurityContextHolder.setContext(previous);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"CONTRIBUTOR", "VERIFIER", "ADMINISTRATOR"})
    void persistedRolesDriveProxiedMethodChecksWithoutAdministratorBypass(String role) throws Exception {
        Client client = loginWithRoles(role);
        mvc.perform(get("/api/v1/auth/me").session(client.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", contains(role)));
        withSessionAuthorities(client, () -> {
            if (role.equals("CONTRIBUTOR")) assertEquals("contributor", probe.contributorOnly());
            else assertThrows(AccessDeniedException.class, probe::contributorOnly);
            if (role.equals("VERIFIER")) assertEquals("verifier", probe.verifierOnly());
            else assertThrows(AccessDeniedException.class, probe::verifierOnly);
            if (role.equals("ADMINISTRATOR")) assertEquals("administrator", probe.administratorOnly());
            else assertThrows(AccessDeniedException.class, probe::administratorOnly);
        });
        // A valid token ensures denial is authorization, not CSRF. No archive endpoint exists.
        mvc.perform(post("/api/v1/villages/1/archive").session(client.session()).header(client.header(), client.token()))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.instance").value("/api/v1/villages/1/archive"))
                .andExpect(jsonPath("$.trace").doesNotExist()).andExpect(jsonPath("$.exception").doesNotExist())
                .andExpect(content().string(not(containsString(password))));
    }

    @Test
    void rolelessPersistedAccountCanReadOwnProfileButHasNoRoleCapabilities() throws Exception {
        Client client = loginWithRoles();
        mvc.perform(get("/api/v1/auth/me").session(client.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.roles").isEmpty());
        withSessionAuthorities(client, () -> {
            assertThrows(AccessDeniedException.class, probe::contributorOnly);
            assertThrows(AccessDeniedException.class, probe::verifierOnly);
            assertThrows(AccessDeniedException.class, probe::administratorOnly);
        });
    }

    @Test
    void persistedMultipleRolesAreCombinedWithoutHierarchy() throws Exception {
        Client client = loginWithRoles("CONTRIBUTOR", "VERIFIER");
        withSessionAuthorities(client, () -> {
            assertEquals("contributor", probe.contributorOnly());
            assertEquals("verifier", probe.verifierOnly());
            assertThrows(AccessDeniedException.class, probe::administratorOnly);
        });
    }

    @Test
    void databaseRoleChangesRequireAnotherLoginToRefreshSessionAuthorities() throws Exception {
        Client client = loggedIn();
        Role verifier = roles.saveAndFlush(new Role("VERIFIER"));
        jdbc.update("insert into user_roles (user_id, role_id) select id, ? from users where username = ?",
                jdbc.queryForObject("select id from roles where name = ?", Long.class, verifier.getName()), username);
        entityManager.clear();
        mvc.perform(get("/api/v1/auth/me").session(client.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", contains("CONTRIBUTOR")));
        withSessionAuthorities(client, () -> assertThrows(AccessDeniedException.class, probe::verifierOnly));
        mvc.perform(post("/api/v1/auth/logout").session(client.session()).header(client.header(), client.token()))
                .andExpect(status().isNoContent());
        Client refreshed = loggedIn();
        mvc.perform(get("/api/v1/auth/me").session(refreshed.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.roles", contains("CONTRIBUTOR", "VERIFIER")));
        withSessionAuthorities(refreshed, () -> assertEquals("verifier", probe.verifierOnly()));
    }

    @Test
    void unmatchedRoutesAreDeniedIncludingForAdministratorAndWithoutCsrfConfusion() throws Exception {
        Client admin = loginWithRoles("ADMINISTRATOR");
        for (String path : new String[]{"/api/v1/unknown", "/api/v1/villages/1/extra", "/test-input", "/actuator/env",
                "/actuator", "/actuator/health/nested", "/api/v1/auth/me/extra"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
            mvc.perform(get(path).session(admin.session())).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.status").value(403)).andExpect(jsonPath("$.instance").value(path));
        }
        mvc.perform(post("/api/v1/villages/1/archive").session(admin.session()).header(admin.header(), admin.token()))
                .andExpect(status().isForbidden());
        Client anonymous = csrf(null);
        mvc.perform(post("/api/v1/villages").session(anonymous.session())
                .header(anonymous.header(), anonymous.token())).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/health", "/actuator/info"})
    void documentedActuatorReadsStayAuthenticated(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        Client client = loggedIn();
        mvc.perform(get(path).session(client.session())).andExpect(status().isOk());
    }

    @Test
    void internalErrorDispatchCanRenderWithoutOpeningErrorEndpoint() throws Exception {
        mvc.perform(get("/error")).andExpect(status().isUnauthorized());
        mvc.perform(get("/error").with(request -> {
                    request.setDispatcherType(jakarta.servlet.DispatcherType.ERROR);
                    return request;
                })
                .requestAttr(jakarta.servlet.RequestDispatcher.ERROR_STATUS_CODE, 500)
                .requestAttr(jakarta.servlet.RequestDispatcher.ERROR_REQUEST_URI, "/original"))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.trace").doesNotExist());
    }
}
