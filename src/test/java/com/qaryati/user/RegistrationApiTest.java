
package com.qaryati.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Testcontainers
class RegistrationApiTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private UserAccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    private static final String REGISTER =
            "/api/v1/auth/register";

    private static final String PASSWORD =
            "SyntheticPassword123!";

    record Client(
            MockHttpSession session,
            String header,
            String token
    ) {
    }

    private String newUsername() {
        return "test-" + UUID.randomUUID();
    }

    private Client csrf() throws Exception {

        MvcResult result = mvc.perform(
                get("/api/v1/auth/csrf")
        )
                .andExpect(status().isOk())
                .andReturn();

        JsonNode response = mapper.readTree(
                result.getResponse().getContentAsString()
        );

        return new Client(
                (MockHttpSession) result.getRequest()
                        .getSession(false),
                response.get("headerName").asString(),
                response.get("token").asString()
        );
    }

    private MvcResult register(
            Object body,
            int expectedStatus
    ) throws Exception {

        Client client = csrf();

        return mvc.perform(
                post(REGISTER)
                        .session(client.session())
                        .header(client.header(), client.token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
        )
                .andExpect(status().is(expectedStatus))
                .andReturn();
    }

    // Test 1: Successful registration and login

    @Test
    void registrationCreatesContributorWithHashedPassword()
            throws Exception {

        String username = newUsername();

        MvcResult result = register(
                Map.of(
                        "username", username,
                        "password", PASSWORD
                ),
                201
        );

        JsonNode response = mapper.readTree(
                result.getResponse().getContentAsString()
        );

        assertEquals(
                username,
                response.get("username").asString()
        );

        assertEquals(
                1,
                response.get("roles").size()
        );

        assertEquals(
                "CONTRIBUTOR",
                response.get("roles").get(0).asString()
        );

        UserAccount account = accounts
                .findByUsername(username)
                .orElseThrow();

        assertTrue(account.isEnabled());

        assertNotEquals(
                PASSWORD,
                account.getPasswordHash()
        );

        assertTrue(
                encoder.matches(
                        PASSWORD,
                        account.getPasswordHash()
                )
        );

        assertFalse(
                result.getResponse()
                        .getContentAsString()
                        .contains(PASSWORD)
        );

        assertFalse(response.has("passwordHash"));

        Client client = csrf();

        mvc.perform(
                post("/api/v1/auth/login")
                        .session(client.session())
                        .header(client.header(), client.token())
                        .contentType(
                                MediaType.APPLICATION_FORM_URLENCODED
                        )
                        .param("username", username)
                        .param("password", PASSWORD)
        )
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.username").value(username)
                )
                .andExpect(
                        jsonPath("$.roles[0]").value("CONTRIBUTOR")
                );
    }

    // Test 2: Duplicate usernames

    @Test
    void duplicateUsernameIsRejected() throws Exception {

        String username = newUsername();

        Map<String, String> body = Map.of(
                "username", username,
                "password", PASSWORD
        );

        register(body, 201);

        register(body, 409);

        assertTrue(accounts.existsByUsername(username));
    }

    // Test 3: Password validation

    @Test
    void shortPasswordIsRejected() throws Exception {

        String username = newUsername();

        register(
                Map.of(
                        "username", username,
                        "password", "123"
                ),
                400
        );

        assertFalse(accounts.existsByUsername(username));
    }

    // Test 4: Privilege escalation prevention

    @Test
    void registrationCannotAssignAdministratorRole()
            throws Exception {

        String username = newUsername();

        register(
                Map.of(
                        "username", username,
                        "password", PASSWORD,
                        "roles", new String[]{"ADMINISTRATOR"}
                ),
                400
        );

        assertFalse(accounts.existsByUsername(username));
    }

    // Test 5: CSRF protection

    @Test
    void registrationWithoutCsrfIsForbidden()
            throws Exception {

        String username = newUsername();

        mvc.perform(
                post(REGISTER)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                mapper.writeValueAsString(
                                        Map.of(
                                                "username", username,
                                                "password", PASSWORD
                                        )
                                )
                        )
        )
                .andExpect(status().isForbidden());

        assertFalse(accounts.existsByUsername(username));
    }

    // Test 6: BCrypt UTF-8 byte limit

    @Test
    void passwordExceedingBcryptByteLimitIsRejected()
            throws Exception {

        String username = newUsername();

        String longPassword = "\u20AC".repeat(25);

        register(
                Map.of(
                        "username", username,
                        "password", longPassword
                ),
                400
        );

        assertFalse(accounts.existsByUsername(username));
    }
}
