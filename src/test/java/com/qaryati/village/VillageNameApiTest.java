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
class VillageNameApiTest {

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
        return "/api/v1/villages/" + villageId + "/names";
    }

    private String body(String name, String type) {
        return mapper.writeValueAsString(
                Map.of("name", name, "nameType", type)
        );
    }

    private long create(
            Client admin,
            long villageId,
            String name
    ) throws Exception {
        MvcResult result = mvc.perform(
                write(admin, post(path(villageId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(name, "HISTORICAL"))
        )
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andReturn();

        long id = json(result).get("id").asLong();

        assertTrue(
                result.getResponse().getHeader("Location")
                        .endsWith(path(villageId) + "/" + id)
        );

        return id;
    }

    @Test
    void administratorCanCreateUpdateDeleteAndReadAudit() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long villageId = village();
        long id = create(admin, villageId, "  Synthetic old name  ");

        mvc.perform(get(path(villageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id))
                .andExpect(jsonPath("$[0].name").value("Synthetic old name"));

        mvc.perform(
                write(admin, put(path(villageId) + "/" + id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Synthetic revised name", "FORMER"))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Synthetic revised name"))
                .andExpect(jsonPath("$.nameType").value("FORMER"));

        mvc.perform(
                write(admin, delete(path(villageId) + "/" + id))
        ).andExpect(status().isNoContent());

        mvc.perform(get(path(villageId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));

        mvc.perform(
                get("/api/v1/audit-logs")
                        .session(admin.session())
                        .param("entityType", "VILLAGE_NAME")
                        .param("entityId", Long.toString(id))
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test
    void writesRequireAdministratorAndCsrf() throws Exception {
        long villageId = village();
        Client anonymous = csrf(null);

        mvc.perform(
                write(anonymous, post(path(villageId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Synthetic name", "FORMER"))
        ).andExpect(status().isUnauthorized());

        Client admin = login("ADMINISTRATOR");
        long id = create(admin, villageId, "Synthetic protected name");

        mvc.perform(
                post(path(villageId))
                        .session(admin.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Synthetic name", "FORMER"))
        ).andExpect(status().isForbidden());

        for (String role : new String[]{"CONTRIBUTOR", "VERIFIER"}) {
            Client client = login(role);

            mvc.perform(
                    write(client, post(path(villageId)))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("Synthetic name", "FORMER"))
            ).andExpect(status().isForbidden());

            mvc.perform(
                    write(client, put(path(villageId) + "/" + id))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body("Synthetic changed name", "FORMER"))
            ).andExpect(status().isForbidden());

            mvc.perform(
                    write(client, delete(path(villageId) + "/" + id))
            ).andExpect(status().isForbidden());
        }
    }

    @Test
    void rejectsInvalidDuplicateAndUnknownFields() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long villageId = village();

        create(admin, villageId, "Synthetic duplicate");

        mvc.perform(
                write(admin, post(path(villageId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Synthetic duplicate", "HISTORICAL"))
        ).andExpect(status().isConflict());

        mvc.perform(
                write(admin, post(path(villageId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("   ", "FORMER"))
        ).andExpect(status().isBadRequest());

        mvc.perform(
                write(admin, post(path(villageId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Synthetic name", "INVALID"))
        ).andExpect(status().isBadRequest());

        mvc.perform(
                write(admin, post(path(villageId)))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(
                                Map.of(
                                        "name", "Synthetic name",
                                        "nameType", "FORMER",
                                        "actorUserId", 123
                                )
                        ))
        ).andExpect(status().isBadRequest());
    }

    @Test
    void cannotModifyANameThroughAnotherVillage() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long firstVillage = village();
        long secondVillage = village();

        long id = create(admin, firstVillage, "Synthetic scoped name");

        mvc.perform(
                write(admin, put(path(secondVillage) + "/" + id))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Synthetic replacement", "FORMER"))
        ).andExpect(status().isNotFound());

        mvc.perform(
                write(admin, delete(path(secondVillage) + "/" + id))
        ).andExpect(status().isNotFound());

        mvc.perform(get(path(firstVillage)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Synthetic scoped name"));
    }
    @Test
void searchFindsVillageByAlternativeNamesWithoutDuplicates() throws Exception {
    Client admin = login("ADMINISTRATOR");
    long villageId = village();

    String searchTerm = "alias-" + UUID.randomUUID();

    create(admin, villageId, searchTerm + " first");
    create(admin, villageId, searchTerm + " second");

    mvc.perform(
            get("/api/v1/villages/search")
                    .param("q", searchTerm)
                    .param("page", "0")
                    .param("size", "1")
    )
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content.length()").value(1))
            .andExpect(jsonPath("$.content[0].id").value(villageId));
}
}