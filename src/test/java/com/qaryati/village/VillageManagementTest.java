package com.qaryati.village;

import com.qaryati.governorate.Governorate;
import com.qaryati.governorate.GovernorateRepository;
import com.qaryati.user.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Real HTTP/security/persistence behavior. Every write targets this disposable PostgreSQL only. */
@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Testcontainers
class VillageManagementTest {
    @Container @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired VillageRepository villages;
    @Autowired VillageService service;
    @Autowired GovernorateRepository governorates;
    @Autowired RoleRepository roles;
    @Autowired UserAccountRepository accounts;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactions;

    record Client(MockHttpSession session, String header, String token) {}

    String tag() { return "synthetic-" + UUID.randomUUID(); }

    Client csrf(MockHttpSession session) throws Exception {
        var request = get("/api/v1/auth/csrf");
        if (session != null) request.session(session);
        MvcResult result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        return new Client((MockHttpSession) result.getRequest().getSession(false),
                body.get("headerName").asString(), body.get("token").asString());
    }

    Client login(String... roleNames) throws Exception {
        Set<Role> persisted = new HashSet<>();
        for (String name : roleNames) {
            persisted.add(roles.findByName(name).orElseGet(() -> roles.saveAndFlush(new Role(name))));
        }
        String username = tag();
        String password = UUID.randomUUID().toString();
        accounts.saveAndFlush(new UserAccount(username, encoder.encode(password), true, persisted));
        Client client = csrf(null);
        mvc.perform(write(client, post("/api/v1/auth/login")).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", username).param("password", password)).andExpect(status().isOk());
        return csrf(client.session());
    }

    MockHttpServletRequestBuilder write(Client client, MockHttpServletRequestBuilder request) {
        return request.session(client.session()).header(client.header(), client.token());
    }

    String body(Map<String, Object> fields) { return mapper.writeValueAsString(fields); }
    String minimal(String name) { return body(Map.of("nameAr", name)); }

    long create(Client client, String content) throws Exception {
        MvcResult result = mvc.perform(write(client, post("/api/v1/villages"))
                .contentType(MediaType.APPLICATION_JSON).content(content)).andExpect(status().isCreated())
                .andExpect(header().exists("Location")).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        assertTrue(result.getResponse().getHeader("Location").endsWith("/api/v1/villages/" + id));
        return id;
    }

    Village fixture(String name, String english, Governorate governorate) {
        Village village = new Village(name);
        village.setNameEn(english);
        village.setGovernorate(governorate);
        return villages.saveAndFlush(village);
    }

    @Test
    void administratorCanCreateReadReplaceSearchAndDeleteWithRealSession() throws Exception {
        Client admin = login("ADMINISTRATOR");
        Governorate governorate = governorates.saveAndFlush(new Governorate("محافظة اختبار اصطناعية", tag()));
        String name = "قرية اختبار اصطناعية " + tag();
        String content = body(Map.of("nameAr", name, "nameEn", "Synthetic village", "governorateId", governorate.getId(),
                "latitude", 31.5, "longitude", 35.25, "elevationM", -10, "landAreaKm2", 1.25,
                "nameOrigin", "Synthetic origin", "localAffiliation", "Synthetic affiliation", "locationDescription", "Synthetic location"));
        long id = create(admin, content);
        mvc.perform(get("/api/v1/villages/{id}", id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.nameAr").value(name)).andExpect(jsonPath("$.nameEn").value("Synthetic village"))
                .andExpect(jsonPath("$.governorateId").value(governorate.getId()))
                .andExpect(jsonPath("$.latitude").value(31.5)).andExpect(jsonPath("$.elevationM").value(-10));
        assertEquals(name, villages.findById(id).orElseThrow().getNameAr());
        mvc.perform(write(admin, put("/api/v1/villages/{id}", id)).contentType(MediaType.APPLICATION_JSON)
                .content(minimal(name + " updated"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.governorateId").value(nullValue()))
                .andExpect(jsonPath("$.nameEn").value(nullValue())).andExpect(jsonPath("$.latitude").value(nullValue()))
                .andExpect(jsonPath("$.landAreaKm2").value(nullValue()));
        assertNull(villages.findById(id).orElseThrow().getNameEn());
        mvc.perform(get("/api/v1/villages/search").param("q", name)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].id").value(id));
        mvc.perform(write(admin, delete("/api/v1/villages/{id}", id))).andExpect(status().isNoContent())
                .andExpect(content().string(""));
        assertFalse(villages.existsById(id));
        assertProblem(get("/api/v1/villages/{id}", id), 404);
    }

    @Test
    void explicitNullsClearOptionalFieldsAndTextIsNotTruncatedOrNormalized() throws Exception {
        Client admin = login("ADMINISTRATOR");
        String name = "  قرية اختبار اصطناعية " + "س".repeat(600) + "  ";
        long id = create(admin, body(Map.of("nameAr", name, "nameEn", " Synthetic English ")));
        mvc.perform(get("/api/v1/villages/{id}", id)).andExpect(status().isOk()).andExpect(jsonPath("$.nameAr").value(name));
        Map<String, Object> replacement = new HashMap<>();
        replacement.put("nameAr", name);
        replacement.put("nameEn", null);
        mvc.perform(write(admin, put("/api/v1/villages/{id}", id)).contentType(MediaType.APPLICATION_JSON)
                .content(body(replacement))).andExpect(status().isOk()).andExpect(jsonPath("$.nameEn").value(nullValue()));
    }

    @ParameterizedTest
    @CsvSource({"-90,-180", "90,180"})
    void coordinateBoundariesAndSmallPositiveAreaAreAccepted(String latitude, String longitude) throws Exception {
        Client admin = login("ADMINISTRATOR");
        long id = create(admin, body(Map.of("nameAr", tag(), "latitude", new java.math.BigDecimal(latitude),
                "longitude", new java.math.BigDecimal(longitude), "landAreaKm2", new java.math.BigDecimal("0.000001"))));
        assertEquals(0, villages.findById(id).orElseThrow().getLatitude().compareTo(new java.math.BigDecimal(latitude)));
    }

    @Test
    void duplicateVillageNamesAreAllowedBecauseSchemaDoesNotMakeThemUnique() throws Exception {
        Client admin = login("ADMINISTRATOR");
        String name = tag();
        long first = create(admin, minimal(name));
        long second = create(admin, minimal(name));
        assertNotEquals(first, second);
        mvc.perform(get("/api/v1/villages/search").param("q", name)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void missingVillagesAndGovernoratesAre404AndDoNotMutateRecords() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long id = fixture(tag(), null, null).getId();
        long count = villages.count();
        String invalidGovernorate = body(Map.of("nameAr", tag(), "governorateId", Long.MAX_VALUE));
        assertProblem(write(admin, post("/api/v1/villages")).contentType(MediaType.APPLICATION_JSON).content(invalidGovernorate), 404);
        assertProblem(write(admin, put("/api/v1/villages/{id}", id)).contentType(MediaType.APPLICATION_JSON).content(invalidGovernorate), 404);
        assertProblem(get("/api/v1/villages/{id}", Long.MAX_VALUE), 404);
        assertProblem(write(admin, put("/api/v1/villages/{id}", Long.MAX_VALUE))
                .contentType(MediaType.APPLICATION_JSON).content(minimal(tag())), 404);
        assertProblem(write(admin, delete("/api/v1/villages/{id}", Long.MAX_VALUE)), 404);
        assertEquals(count, villages.count());
        assertTrue(villages.existsById(id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"nameAr\":\" \"}", "{\"nameAr\":null}",
            "{\"nameAr\":\"synthetic\",\"latitude\":90.01}", "{\"nameAr\":\"synthetic\",\"latitude\":-90.01}",
            "{\"nameAr\":\"synthetic\",\"longitude\":180.01}", "{\"nameAr\":\"synthetic\",\"longitude\":-180.01}",
            "{\"nameAr\":\"synthetic\",\"landAreaKm2\":0}", "{\"nameAr\":\"synthetic\",\"landAreaKm2\":-1}",
            "{\"nameAr\":\"synthetic\",\"governorateId\":0}"})
    void invalidVillageFieldsAre400WithFieldErrorsAndNoInsert(String content) throws Exception {
        Client admin = login("ADMINISTRATOR");
        long count = villages.count();
        mvc.perform(write(admin, post("/api/v1/villages")).contentType(MediaType.APPLICATION_JSON).content(content))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").isNotEmpty())
                .andExpect(jsonPath("$.instance").value("/api/v1/villages"));
        assertEquals(count, villages.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"id", "roles", "verificationStatus", "createdAt", "updatedAt"})
    void privilegedOrUnknownFieldsAreRejected(String field) throws Exception {
        Client admin = login("ADMINISTRATOR");
        long count = villages.count();
        assertProblem(write(admin, post("/api/v1/villages")).contentType(MediaType.APPLICATION_JSON)
                .content(body(Map.of("nameAr", "Synthetic test", field, "untrusted"))), 400);
        assertEquals(count, villages.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "not-an-id", "9223372036854775808"})
    void invalidIdentifiersAre400(String id) throws Exception {
        assertProblem(get("/api/v1/villages/" + id), 400);
    }

    @Test
    void searchMatchesArabicEnglishLiteralWildcardsAndCombinedGovernorate() throws Exception {
        String term = tag();
        Governorate one = governorates.saveAndFlush(new Governorate("اختبار اصطناعي", tag()));
        Governorate two = governorates.saveAndFlush(new Governorate("اختبار اصطناعي", tag()));
        Village first = fixture("قرية اختبار اصطناعية " + term, "MiXeD " + term + "%_\\", one);
        fixture("قرية اختبار اصطناعية " + term, "Another " + term, two);
        mvc.perform(get("/api/v1/villages/search").param("q", term).param("governorateId", one.getId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(first.getId()));
        mvc.perform(get("/api/v1/villages/search").param("q", "  MIXED " + term + "%_\\  "))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/v1/villages/search").param("q", "قرية اختبار اصطناعية " + term))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/v1/villages/search").param("q", "' OR 1=1 -- " + term))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/api/v1/villages/search").param("governorateId", Long.toString(Long.MAX_VALUE)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void paginationIsStableWithMetadataBoundariesAndUniqueTieBreaker() throws Exception {
        String name = tag();
        long first = fixture(name, "same", null).getId();
        long second = fixture(name, "same", null).getId();
        long third = fixture(name, "same", null).getId();
        mvc.perform(get("/api/v1/villages/search").param("q", name).param("size", "2").param("sort", "nameAr").param("direction", "desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[*].id", contains((int) first, (int) second)))
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(true)).andExpect(jsonPath("$.last").value(false));
        mvc.perform(get("/api/v1/villages/search").param("q", name).param("size", "2").param("page", "1").param("sort", "nameAr").param("direction", "desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(third)).andExpect(jsonPath("$.last").value(true));
        mvc.perform(get("/api/v1/villages/search").param("q", name).param("page", "99"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty()).andExpect(jsonPath("$.totalElements").value(3));
        mvc.perform(get("/api/v1/villages/search").param("q", name).param("sort", "id").param("direction", "desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[*].id", contains((int) third, (int) second, (int) first)))
                .andExpect(jsonPath("$.size").value(20));
        mvc.perform(get("/api/v1/villages/search").param("q", tag()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty()).andExpect(jsonPath("$.totalPages").value(0));
    }

    @Test
    void bothNameSortFieldsAndPostgresNullOrderingAreAppliedInDatabase() throws Exception {
        String term = tag();
        long b = fixture(term + "B", "Zulu", null).getId();
        long a = fixture(term + "A", "Alpha", null).getId();
        long c = fixture(term + "C", null, null).getId();
        mvc.perform(get("/api/v1/villages/search").param("q", term).param("sort", "nameEn"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[*].id", contains((int) a, (int) b, (int) c)));
        mvc.perform(get("/api/v1/villages/search").param("q", term).param("sort", "nameEn").param("direction", "desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[*].id", contains((int) c, (int) b, (int) a)));
        mvc.perform(get("/api/v1/villages/search").param("q", term).param("sort", "nameAr").param("direction", "desc"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[*].id", contains((int) c, (int) b, (int) a)));
    }

    @ParameterizedTest
    @CsvSource({"page,-1", "page,no", "page,2147483648", "size,0", "size,-1", "size,101", "size,no",
            "sort,passwordHash", "sort,nameAr;drop table villages", "direction,sideways", "direction,DESC", "governorateId,0", "governorateId,no"})
    void invalidPaginationAndSortInputsAre400(String field, String value) throws Exception {
        assertProblem(get("/api/v1/villages/search").param(field, value), 400);
    }

    @Test
    void offsetOverflowIs400AndCollectionIsPaginatedWithoutFilters() throws Exception {
        assertProblem(get("/api/v1/villages/search").param("page", "2147483647").param("size", "100"), 400);
        assertProblem(get("/api/v1/villages").param("page", "2147483647").param("size", "100"), 400);
        fixture("قرية اختبار اصطناعية " + tag(), "collection-a", null);
        fixture("قرية اختبار اصطناعية " + tag(), "collection-b", null);
        long total = villages.count();
        mvc.perform(get("/api/v1/villages").param("page", "0").param("size", "1").param("q", "ignored"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.size").value(1)).andExpect(jsonPath("$.totalElements").value(total))
                .andExpect(jsonPath("$.sort").value("id")).andExpect(jsonPath("$.direction").value("asc"));
    }

    @Test
    void collectionSortsInTheDatabase() throws Exception {
        fixture("قرية اختبار اصطناعية " + tag(), "collection-sort", null);
        Object[] newest = villages.findAll(org.springframework.data.domain.Sort.by("id").descending()).stream()
                .limit(3).map(v -> v.getId().intValue()).toArray();
        mvc.perform(get("/api/v1/villages").param("sort", "id").param("direction", "desc").param("size", "3"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.direction").value("desc"))
                .andExpect(jsonPath("$.content[*].id", contains(newest)));
    }

    @ParameterizedTest
    @CsvSource({"page,-1", "page,no", "size,0", "size,101", "sort,passwordHash", "direction,DESC"})
    void invalidCollectionPaginationIs400(String field, String value) throws Exception {
        assertProblem(get("/api/v1/villages").param(field, value), 400);
    }

    @ParameterizedTest
    @ValueSource(strings = {"CONTRIBUTOR", "VERIFIER", "NONE"})
    void unauthorizedRolesCannotMutateThroughHttpOrServiceProxy(String role) throws Exception {
        Client client = role.equals("NONE") ? login() : login(role);
        Village village = fixture(tag(), null, null);
        long count = villages.count();
        for (MockHttpServletRequestBuilder request : List.of(post("/api/v1/villages"),
                put("/api/v1/villages/" + village.getId()), delete("/api/v1/villages/" + village.getId()))) {
            assertProblem(write(client, request).contentType(MediaType.APPLICATION_JSON).content(minimal("Synthetic overwrite")), 403);
        }
        SecurityContext previous = SecurityContextHolder.getContext();
        try {
            SecurityContextHolder.setContext((SecurityContext) client.session().getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY));
            VillageRequest request = new VillageRequest(null, "Synthetic overwrite", null, null, null, null, null, null, null, null);
            assertThrows(AccessDeniedException.class, () -> service.create(request));
            assertThrows(AccessDeniedException.class, () -> service.replace(village.getId(), request));
            assertThrows(AccessDeniedException.class, () -> service.delete(village.getId()));
        } finally { SecurityContextHolder.setContext(previous); }
        assertEquals(count, villages.count());
        assertEquals(village.getNameAr(), villages.findById(village.getId()).orElseThrow().getNameAr());
    }

    @Test
    void anonymousWritesRequireAuthenticationAndAdministratorWritesRequireCsrf() throws Exception {
        Client anonymous = csrf(null);
        Client admin = login("ADMINISTRATOR");
        long id = fixture(tag(), null, null).getId();
        long count = villages.count();
        for (MockHttpServletRequestBuilder request : List.of(post("/api/v1/villages"), put("/api/v1/villages/" + id), delete("/api/v1/villages/" + id))) {
            assertProblem(write(anonymous, request).contentType(MediaType.APPLICATION_JSON).content(minimal(tag())), 401);
        }
        for (MockHttpServletRequestBuilder request : List.of(post("/api/v1/villages"), put("/api/v1/villages/" + id), delete("/api/v1/villages/" + id))) {
            assertProblem(request.session(admin.session()).contentType(MediaType.APPLICATION_JSON).content(minimal(tag())), 403);
        }
        assertEquals(count, villages.count());
        assertTrue(villages.existsById(id));
    }

    @ParameterizedTest
    @ValueSource(strings = {"names", "outgoingNeighbor", "incomingNeighbor", "population", "history", "heritage", "economy", "facility"})
    void everyExistingVillageForeignKeyBlocksDeletionWithoutLosingData(String kind) throws Exception {
        Client admin = login("ADMINISTRATOR");
        long id = fixture(tag(), null, null).getId();
        String table;
        long dependency;
        switch (kind) {
            case "names" -> { table = "village_names"; dependency = jdbc.queryForObject("insert into village_names(village_id,name) values (?,?) returning id", Long.class, id, tag()); }
            case "outgoingNeighbor", "incomingNeighbor" -> {
                table = "village_neighbors";
                long other = fixture(tag(), null, null).getId();
                dependency = jdbc.queryForObject("insert into village_neighbors(village_id,neighbor_village_id) values (?,?) returning id", Long.class,
                        kind.equals("outgoingNeighbor") ? id : other, kind.equals("outgoingNeighbor") ? other : id);
            }
            case "population" -> {
                table = "population_records";
                long source = jdbc.queryForObject("insert into sources(title) values (?) returning id", Long.class, tag());
                dependency = jdbc.queryForObject("insert into population_records(village_id,source_id,population_value,reference_year) values (?,?,0,2026) returning id", Long.class, id, source);
            }
            case "history" -> { table = "history_entries"; dependency = jdbc.queryForObject("insert into history_entries(village_id,description) values (?,?) returning id", Long.class, id, tag()); }
            case "heritage" -> { table = "heritage_items"; dependency = jdbc.queryForObject("insert into heritage_items(village_id,name) values (?,?) returning id", Long.class, id, tag()); }
            case "economy" -> { table = "economic_activities"; dependency = jdbc.queryForObject("insert into economic_activities(village_id,name) values (?,?) returning id", Long.class, id, tag()); }
            default -> { table = "facilities"; dependency = jdbc.queryForObject("insert into facilities(village_id,name) values (?,?) returning id", Long.class, id, tag()); }
        }
        mvc.perform(write(admin, delete("/api/v1/villages/{id}", id))).andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409)).andExpect(jsonPath("$.detail").value("The village has dependent records and cannot be deleted."))
                .andExpect(content().string(not(containsString("fk_")))).andExpect(jsonPath("$.trace").doesNotExist());
        assertTrue(villages.existsById(id));
        // Table is selected solely by the closed test-fixture switch above, never by a client.
        assertEquals(1L, jdbc.queryForObject("select count(*) from " + table + " where id = ?", Long.class, dependency));
    }

    @Test
    void concurrentDependencyCommitCannotBeLostByDeletion() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long id = fixture(tag(), null, null).getId();
        var inserted = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var writer = executor.submit(() -> new org.springframework.transaction.support.TransactionTemplate(transactions)
                    .executeWithoutResult(status -> {
                        jdbc.update("insert into village_names(village_id,name) values (?,?)", id, "Synthetic concurrent dependency");
                        inserted.countDown();
                        try { if (!release.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Fixture timeout"); }
                        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IllegalStateException("Fixture interrupted"); }
                    }));
            assertTrue(inserted.await(10, java.util.concurrent.TimeUnit.SECONDS));
            var deletion = executor.submit(() -> mvc.perform(write(admin, delete("/api/v1/villages/{id}", id))).andReturn());
            release.countDown();
            writer.get(15, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(409, deletion.get(15, java.util.concurrent.TimeUnit.SECONDS).getResponse().getStatus());
            assertTrue(villages.existsById(id));
            assertEquals(1L, jdbc.queryForObject("select count(*) from village_names where village_id = ?", Long.class, id));
        } finally { release.countDown(); executor.shutdownNow(); }
    }

    void assertProblem(MockHttpServletRequestBuilder request, int status) throws Exception {
        mvc.perform(request).andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.type").value("about:blank")).andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.detail").isNotEmpty()).andExpect(jsonPath("$.instance").isNotEmpty())
                .andExpect(jsonPath("$.trace").doesNotExist());
    }
}
