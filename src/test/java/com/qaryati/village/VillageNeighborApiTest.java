package com.qaryati.village;

import com.qaryati.user.*;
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Testcontainers
class VillageNeighborApiTest {

    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres =
            new PostgreSQLContainer("postgres:17");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper mapper;

    @Autowired
    private VillageRepository villages;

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
        return villages.saveAndFlush(
                new Village("Synthetic village " + UUID.randomUUID())
        ).getId();
    }

    private String path(long villageId) {
        return "/api/v1/villages/" + villageId + "/neighbors";
    }

    private String body(String description) {
        return mapper.writeValueAsString(
                Map.of("relationshipDescription", description)
        );
    }

    private MvcResult link(
            Client client,
            long villageId,
            long neighborId,
            String description,
            int expectedStatus
    ) throws Exception {
        return mvc.perform(
                write(
                        client,
                        put(path(villageId) + "/" + neighborId)
                )
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(description))
        )
                .andExpect(status().is(expectedStatus))
                .andReturn();
    }

    @Test
    void administratorCanLinkUpdateUnlinkAndReadAudit() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long first = village();
        long second = village();
        String relationshipPath = path(first) + "/" + second;

        MvcResult created = link(
                admin, first, second, "Synthetic east neighbor", 201
        );

        long relationshipId = json(created).get("id").asLong();

        assertNotNull(created.getResponse().getHeader("Location"));
        assertTrue(
                created.getResponse().getHeader("Location")
                        .endsWith(relationshipPath)
        );

        MvcResult repeated = link(
                admin, first, second, "Synthetic east neighbor", 200
        );

        assertEquals(
                relationshipId,
                json(repeated).get("id").asLong()
        );

        mvc.perform(get(path(first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].villageId").value(first))
                .andExpect(jsonPath("$[0].neighborVillageId").value(second));

        mvc.perform(get(path(second)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        link(admin, first, second, "Synthetic updated description", 200);

        mvc.perform(get(path(first)))
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$[0].relationshipDescription")
                                .value("Synthetic updated description")
                );

        mvc.perform(write(admin, delete(relationshipPath)))
                .andExpect(status().isNoContent());

        mvc.perform(write(admin, delete(relationshipPath)))
                .andExpect(status().isNoContent());

        mvc.perform(get(path(first)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mvc.perform(
                get("/api/v1/audit-logs")
                        .session(admin.session())
                        .param("entityType", "VILLAGE_NEIGHBOR")
                        .param("entityId", Long.toString(relationshipId))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void writesRequireAdministratorAndCsrf() throws Exception {
        long first = village();
        long second = village();
        String relationshipPath = path(first) + "/" + second;

        Client anonymous = csrf(null);

        link(anonymous, first, second, "Synthetic description", 401);

        mvc.perform(write(anonymous, delete(relationshipPath)))
                .andExpect(status().isUnauthorized());

        Client admin = login("ADMINISTRATOR");
        link(admin, first, second, "Synthetic description", 201);

        mvc.perform(
                put(relationshipPath)
                        .session(admin.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Synthetic change"))
        ).andExpect(status().isForbidden());

        mvc.perform(
                delete(relationshipPath).session(admin.session())
        ).andExpect(status().isForbidden());

        for (String role : new String[]{"CONTRIBUTOR", "VERIFIER"}) {
            Client client = login(role);

            link(client, first, second, "Synthetic change", 403);

            mvc.perform(write(client, delete(relationshipPath)))
                    .andExpect(status().isForbidden());
        }
    }

    @Test
    void rejectsSelfRelationshipAndMissingVillages() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long villageId = village();

        link(admin, villageId, villageId, "Synthetic self link", 409);

        link(
                admin, villageId, Long.MAX_VALUE,
                "Synthetic missing neighbor", 404
        );

        link(
                admin, Long.MAX_VALUE, villageId,
                "Synthetic missing village", 404
        );

        mvc.perform(get(path(Long.MAX_VALUE)))
                .andExpect(status().isNotFound());

        mvc.perform(
                write(
                        admin,
                        delete(path(villageId) + "/" + Long.MAX_VALUE)
                )
        ).andExpect(status().isNotFound());
    }

    @Test
    void validatesDescriptionAndRejectsUnknownFields() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long first = village();
        long second = village();
        String relationshipPath = path(first) + "/" + second;

        link(admin, first, second, "x".repeat(4001), 400);

        mvc.perform(
                write(admin, put(relationshipPath))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(
                                Map.of(
                                        "relationshipDescription", "Synthetic",
                                        "actorUserId", 123
                                )
                        ))
        ).andExpect(status().isBadRequest());

        mvc.perform(
                write(admin, put(relationshipPath))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        )
                .andExpect(status().isCreated())
                .andExpect(
                        jsonPath("$.relationshipDescription").isEmpty()
                );

        mvc.perform(get(path(0)))
                .andExpect(status().isBadRequest());

        mvc.perform(
                write(admin, put(path(first) + "/0"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}")
        ).andExpect(status().isBadRequest());
    }

    @Test
    void linkedVillagesCannotBeDeletedUntilUnlinked() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long first = village();
        long second = village();

        link(admin, first, second, "Synthetic relationship", 201);

        mvc.perform(
                write(admin, delete("/api/v1/villages/" + first))
        ).andExpect(status().isConflict());

        mvc.perform(
                write(admin, delete("/api/v1/villages/" + second))
        ).andExpect(status().isConflict());

        mvc.perform(
                write(admin, delete(path(first) + "/" + second))
        ).andExpect(status().isNoContent());

        mvc.perform(
                write(admin, delete("/api/v1/villages/" + first))
        ).andExpect(status().isNoContent());

        mvc.perform(
                write(admin, delete("/api/v1/villages/" + second))
        ).andExpect(status().isNoContent());
    }
}