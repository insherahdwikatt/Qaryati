package com.qaryati.economy;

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

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Testcontainers
class EconomicActivityApiTest {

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
        return "/api/v1/villages/" + villageId + "/economic-activities";
    }

    private Map<String, Object> activityBody(long sourceId) {
        Map<String, Object> body = new HashMap<>();

        body.put("sourceId", sourceId);
        body.put("name", "Synthetic agriculture " + UUID.randomUUID());
        body.put("activityType", "AGRICULTURE");
        body.put("description", "Synthetic economic description");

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
                activityBody(sourceId),
                201
        );

        return json(result).get("id").asLong();
    }

    @Test
    void pendingActivityBecomesPublicOnlyAfterAdministratorApproval()
            throws Exception {
        Client author = login();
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
                        .param("entityType", "ECONOMIC_ACTIVITY")
                        .param("entityId", Long.toString(id))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void rejectionRequiresReasonAndRemainsPrivate()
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
                        "reason", "Synthetic unsupported claim"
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
                                .value("Synthetic unsupported claim")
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
    void onlyOwnerCanEditPendingActivityAndStaleVersionsAreRejected()
            throws Exception {
        Client author = login();
        Client stranger = login("CONTRIBUTOR");
        Client admin = login("ADMINISTRATOR");

        long villageId = village();
        long sourceId = source();
        long id = create(author, villageId, sourceId);
        String detail = path(villageId) + "/" + id;

        Map<String, Object> updated = activityBody(sourceId);
        updated.put("description", "Synthetic corrected description");

        Map<String, Object> request = Map.of(
                "expectedVersion", 0,
                "activity", updated
        );

        send(stranger, put(detail), request, 404);
        send(admin, put(detail), request, 403);

        MvcResult changed = send(author, put(detail), request, 200);

        assertEquals(1L, json(changed).get("version").asLong());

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
                Map.of("expectedVersion", 1, "activity", updated),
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

        send(
                reviewer,
                post(detail + "/review"),
                Map.of(
                        "expectedVersion", 9,
                        "decision", "APPROVE"
                ),
                409
        );

        send(reviewer, post(detail + "/review"), decision, 200);

        send(
                author,
                put(detail),
                Map.of(
                        "expectedVersion", 1,
                        "activity", activityBody(sourceId)
                ),
                409
        );
    }

    @Test
    void validatesSubmissionsAndKeepsLegacyActivitiesPrivate()
            throws Exception {
        Client author = login();
        Client admin = login("ADMINISTRATOR");
        Client anonymous = csrf(null);

        long villageId = village();
        long sourceId = source();

        send(
                anonymous,
                post(path(villageId)),
                activityBody(sourceId),
                401
        );

        Map<String, Object> invalid = activityBody(sourceId);
        invalid.put("createdBy", 123);
        send(author, post(path(villageId)), invalid, 400);

        invalid = activityBody(sourceId);
        invalid.put("verificationStatus", "APPROVED");
        send(author, post(path(villageId)), invalid, 400);

        invalid = activityBody(sourceId);
        invalid.put("name", "   ");
        send(author, post(path(villageId)), invalid, 400);

        invalid = activityBody(sourceId);
        invalid.put("activityType", "   ");
        send(author, post(path(villageId)), invalid, 400);

        invalid = activityBody(sourceId);
        invalid.put("description", "   ");
        send(author, post(path(villageId)), invalid, 400);

        invalid = activityBody(sourceId);
        invalid.remove("sourceId");
        send(author, post(path(villageId)), invalid, 400);

        send(
                author,
                post(path(villageId)),
                activityBody(Long.MAX_VALUE),
                404
        );

        send(
                author,
                post(path(Long.MAX_VALUE)),
                activityBody(sourceId),
                404
        );

        Long legacyId = jdbc.queryForObject(
                """
                INSERT INTO economic_activities (
                    village_id,
                    name
                )
                VALUES (?, ?)
                RETURNING id
                """,
                Long.class,
                villageId,
                "Synthetic legacy activity"
        );

        String legacyDetail = path(villageId) + "/" + legacyId;

        mvc.perform(get(legacyDetail))
                .andExpect(status().isNotFound());

        mvc.perform(get(path(villageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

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

    @Test
    void identicalUpdateKeepsVersionAndDoesNotAddAuditEntry()
            throws Exception {
        Client author = login();
        Client admin = login("ADMINISTRATOR");

        long villageId = village();
        long sourceId = source();
        Map<String, Object> body = activityBody(sourceId);

        MvcResult created = send(
                author,
                post(path(villageId)),
                body,
                201
        );

        long id = json(created).get("id").asLong();

        MvcResult unchanged = send(
                author,
                put(path(villageId) + "/" + id),
                Map.of(
                        "expectedVersion", 0,
                        "activity", body
                ),
                200
        );

        assertEquals(0L, json(unchanged).get("version").asLong());

        mvc.perform(
                get("/api/v1/audit-logs")
                        .session(admin.session())
                        .param("entityType", "ECONOMIC_ACTIVITY")
                        .param("entityId", Long.toString(id))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void linkedSourceAndVillageCannotBeDeleted()
            throws Exception {
        Client author = login();
        Client admin = login("ADMINISTRATOR");

        long villageId = village();
        long sourceId = source();
        long id = create(author, villageId, sourceId);

        mvc.perform(
                write(
                        admin,
                        delete("/api/v1/sources/" + sourceId)
                )
        ).andExpect(status().isConflict());

        mvc.perform(
                write(
                        admin,
                        delete("/api/v1/villages/" + villageId)
                )
        ).andExpect(status().isConflict());

        mvc.perform(
                get(path(villageId) + "/" + id)
                        .session(author.session())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source.id").value(sourceId));
    }

    @Test
    void searchFiltersAndPaginationRespectVisibility()
            throws Exception {
        Client author = login();
        Client admin = login("ADMINISTRATOR");

        long villageId = village();
        long sourceId = source();

        Map<String, Object> body = activityBody(sourceId);
        body.put("name", "Synthetic olive activity");

        long approvedId = json(send(
                author,
                post(path(villageId)),
                body,
                201
        )).get("id").asLong();

        send(
                admin,
                post(path(villageId) + "/" + approvedId + "/review"),
                Map.of(
                        "expectedVersion", 0,
                        "decision", "APPROVE"
                ),
                200
        );

        create(author, villageId, sourceId);

        mvc.perform(
                get(path(villageId))
                        .param("q", "olive")
                        .param("activityType", "AGRICULTURE")
                        .param("sourceId", Long.toString(sourceId))
                        .param("sort", "name")
                        .param("direction", "desc")
                        .param("size", "1")
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(approvedId));

        mvc.perform(
                get(path(villageId))
                        .param("verificationStatus", "PENDING")
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mvc.perform(
                get(path(villageId))
                        .session(author.session())
                        .param("verificationStatus", "PENDING")
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mvc.perform(
                get(path(villageId))
                        .param("q", "%")
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(0));

        mvc.perform(
                get(path(villageId))
                        .param("sort", "createdBy")
        ).andExpect(status().isBadRequest());
    }
}