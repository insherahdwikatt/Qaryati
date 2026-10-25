package com.qaryati.history;

import com.qaryati.user.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Testcontainers
class HistoryEntryApiTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private RoleRepository roles;

    @Autowired
    private UserAccountRepository accounts;

    @Autowired
    private PasswordEncoder encoder;

    record Client(
            MockHttpSession session,
            String header,
            String token
    ) {
    }

    private JsonNode json(MvcResult result) throws Exception {
        return mapper.readTree(
                result.getResponse().getContentAsString()
        );
    }

    private Client csrf(MockHttpSession session) throws Exception {
        var request = get("/api/v1/auth/csrf");

        if (session != null) {
            request.session(session);
        }

        MvcResult result = mvc.perform(request)
                .andExpect(status().isOk())
                .andReturn();

        JsonNode response = json(result);

        return new Client(
                (MockHttpSession) result.getRequest().getSession(false),
                response.get("headerName").asString(),
                response.get("token").asString()
        );
    }

    private Client login(String... roleNames) throws Exception {
        Set<Role> persistedRoles = new HashSet<>();

        for (String roleName : roleNames) {
            Role role = roles.findByName(roleName)
                    .orElseGet(() ->
                            roles.saveAndFlush(new Role(roleName))
                    );

            persistedRoles.add(role);
        }

        String username = "synthetic-" + UUID.randomUUID();
        String password = UUID.randomUUID().toString();

        accounts.saveAndFlush(
                new UserAccount(
                        username,
                        encoder.encode(password),
                        true,
                        persistedRoles
                )
        );

        Client client = csrf(null);

        mvc.perform(
                write(client, post("/api/v1/auth/login"))
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("username", username)
                        .param("password", password)
        ).andExpect(status().isOk());

        return csrf(client.session());
    }

    private MockHttpServletRequestBuilder write(
            Client client,
            MockHttpServletRequestBuilder request
    ) {
        return request
                .session(client.session())
                .header(client.header(), client.token());
    }

    private long village() {
        return jdbc.queryForObject(
                "INSERT INTO villages (name_ar) VALUES (?) RETURNING id",
                Long.class,
                "Synthetic village " + UUID.randomUUID()
        );
    }

    private long source() {
        return jdbc.queryForObject(
                "INSERT INTO sources (title) VALUES (?) RETURNING id",
                Long.class,
                "Synthetic source " + UUID.randomUUID()
        );
    }

    private String path(long villageId) {
        return "/api/v1/villages/" + villageId + "/history-entries";
    }

    private Map<String, Object> entryBody(long sourceId) {
        Map<String, Object> body = new HashMap<>();

        body.put("sourceId", sourceId);
        body.put("entryType", "EVENT");
        body.put("title", "Synthetic event " + UUID.randomUUID());
        body.put("description", "Synthetic historical description");
        body.put("eventYear", 2000);
        body.put("eventDate", "2000-01-01");

        return body;
    }

    private MvcResult send(
            Client client,
            MockHttpServletRequestBuilder request,
            Object body,
            int expectedStatus
    ) throws Exception {
        return mvc.perform(
                write(client, request)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(body))
        )
                .andExpect(status().is(expectedStatus))
                .andReturn();
    }

    private long create(
            Client client,
            long villageId,
            long sourceId
    ) throws Exception {
        MvcResult result = send(
                client,
                post(path(villageId)),
                entryBody(sourceId),
                201
        );

        mvc.perform(
                get(path(villageId))
                        .session(client.session())
        ).andExpect(status().isOk());

        return json(result).get("id").asLong();
    }

    @Test
    void pendingEntryBecomesPublicOnlyAfterAdministratorApproval()
            throws Exception {
        Client author = login("CONTRIBUTOR");
        Client admin = login("ADMINISTRATOR");

        long villageId = village();
        long sourceId = source();
        long id = create(author, villageId, sourceId);
        String detail = path(villageId) + "/" + id;

        mvc.perform(get(detail))
                .andExpect(status().isNotFound());

        mvc.perform(get(path(villageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mvc.perform(get(detail).session(author.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.version").value(0))
                .andExpect(jsonPath("$.createdBy").isNumber());

        send(
                admin,
                post(detail + "/review"),
                Map.of(
                        "expectedVersion", 0,
                        "decision", "APPROVE",
                        "reason", "Synthetic source checked"
                ),
                200
        );

        mvc.perform(get(detail))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("APPROVED"))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.source.id").value(sourceId))
                .andExpect(jsonPath("$.createdBy").isEmpty())
                .andExpect(jsonPath("$.reviewedBy").isEmpty())
                .andExpect(jsonPath("$.reviewedAt").isEmpty())
                .andExpect(jsonPath("$.decisionReason").isEmpty());

        mvc.perform(get(path(villageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mvc.perform(
                get("/api/v1/audit-logs")
                        .session(admin.session())
                        .param("entityType", "HISTORY_ENTRY")
                        .param("entityId", Long.toString(id))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void registeredUserWithoutRolesCanSubmitAndSeeRejectionReason()
            throws Exception {
        Client author = login();
        Client stranger = login("VERIFIER");
        Client admin = login("ADMINISTRATOR");

        long villageId = village();
        long id = create(author, villageId, source());
        String detail = path(villageId) + "/" + id;

        mvc.perform(get(detail).session(stranger.session()))
                .andExpect(status().isNotFound());

        send(
                admin,
                post(detail + "/review"),
                Map.of(
                        "expectedVersion", 0,
                        "decision", "REJECT",
                        "reason", "   "
                ),
                400
        );

        send(
                admin,
                post(detail + "/review"),
                Map.of(
                        "expectedVersion", 0,
                        "decision", "REJECT",
                        "reason", "Synthetic source does not support the claim"
                ),
                200
        );

        mvc.perform(get(detail))
                .andExpect(status().isNotFound());

        mvc.perform(get(detail).session(author.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verificationStatus").value("REJECTED"))
                .andExpect(
                        jsonPath("$.decisionReason")
                                .value("Synthetic source does not support the claim")
                );

        send(
                admin,
                post(detail + "/review"),
                Map.of(
                        "expectedVersion", 1,
                        "decision", "APPROVE"
                ),
                409
        );
    }

    @Test
    void onlyOwnerCanEditPendingEntryAndStaleVersionsAreRejected()
            throws Exception {
        Client author = login("VERIFIER");
        Client stranger = login("CONTRIBUTOR");

        long villageId = village();
        long sourceId = source();
        long id = create(author, villageId, sourceId);
        String detail = path(villageId) + "/" + id;

        Map<String, Object> updated = entryBody(sourceId);
        updated.put("description", "Synthetic corrected description");

        Map<String, Object> request = Map.of(
                "expectedVersion", 0,
                "entry", updated
        );

        send(stranger, put(detail), request, 404);

        MvcResult changed = send(
                author,
                put(detail),
                request,
                200
        );

        org.junit.jupiter.api.Assertions.assertEquals(
                1,
                json(changed).get("version").asLong()
        );

        send(author, put(detail), request, 409);

        mvc.perform(get(detail).session(author.session()))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.description")
                                .value("Synthetic corrected description")
                );

        send(
                author,
                put(path(village()) + "/" + id),
                Map.of("expectedVersion", 1, "entry", updated),
                404
        );
    }

    @Test
    void reviewRequiresAnotherAdministratorAndCsrf()
            throws Exception {
        Client author = login("ADMINISTRATOR");
        Client reviewer = login("ADMINISTRATOR");
        Client verifier = login("VERIFIER");

        long villageId = village();
        long sourceId = source();
        long id = create(author, villageId, sourceId);
        String detail = path(villageId) + "/" + id;

        Map<String, Object> decision = Map.of(
                "expectedVersion", 0,
                "decision", "APPROVE"
        );

        send(author, post(detail + "/review"), decision, 403);
        send(verifier, post(detail + "/review"), decision, 403);

        mvc.perform(
                post(detail + "/review")
                        .session(reviewer.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(decision))
        ).andExpect(status().isForbidden());

        send(reviewer, post(detail + "/review"), decision, 200);

        send(
                author,
                put(detail),
                Map.of(
                        "expectedVersion", 1,
                        "entry", entryBody(sourceId)
                ),
                409
        );
    }

    @Test
    void validatesSubmissionsAndKeepsLegacyEntriesPrivate()
            throws Exception {
        Client author = login("CONTRIBUTOR");
        Client admin = login("ADMINISTRATOR");
        Client anonymous = csrf(null);

        long villageId = village();
        long sourceId = source();

        send(
                anonymous,
                post(path(villageId)),
                entryBody(sourceId),
                401
        );

        Map<String, Object> invalid = entryBody(sourceId);
        invalid.put("createdBy", 123);
        send(author, post(path(villageId)), invalid, 400);

        invalid = entryBody(sourceId);
        invalid.put("description", "   ");
        send(author, post(path(villageId)), invalid, 400);

        invalid = entryBody(sourceId);
        invalid.put("eventDate", "2001-01-01");
        send(author, post(path(villageId)), invalid, 400);

        invalid = entryBody(sourceId);
        invalid.remove("eventDate");
        invalid.put(
                "eventYear",
                LocalDate.now(ZoneOffset.UTC).getYear() + 1
        );
        send(author, post(path(villageId)), invalid, 400);

        send(
                author,
                post(path(villageId)),
                entryBody(Long.MAX_VALUE),
                404
        );

        send(
                author,
                post(path(Long.MAX_VALUE)),
                entryBody(sourceId),
                404
        );

        Long legacyId = jdbc.queryForObject(
                """
                INSERT INTO history_entries (
                    village_id,
                    description,
                    verification_status
                )
                VALUES (?, ?, 'APPROVED')
                RETURNING id
                """,
                Long.class,
                villageId,
                "Synthetic legacy description"
        );

        String legacyDetail = path(villageId) + "/" + legacyId;

        mvc.perform(get(legacyDetail))
                .andExpect(status().isNotFound());

        mvc.perform(get(legacyDetail).session(admin.session()))
                .andExpect(status().isOk());

        send(
                admin,
                post(legacyDetail + "/review"),
                Map.of(
                        "expectedVersion", 0,
                        "decision", "APPROVE"
                ),
                409
        );
    }
}