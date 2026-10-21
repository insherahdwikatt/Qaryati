package com.qaryati.source;

import com.qaryati.audit.*;
import com.qaryati.user.*;
import com.qaryati.village.*;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.*;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Every fixture and trigger targets a disposable PostgreSQL. No mock users or synthetic CSRF tokens. */
@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Testcontainers
class SourceProvenanceAuditTest {
    @Container @ServiceConnection static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired SourceRepository sources;
    @Autowired VillageRepository villages;
    @Autowired VillageSourceRepository links;
    @Autowired AuditRepository audits;
    @Autowired SourceService sourceService;
    @Autowired VillageSourceService linkService;
    @Autowired AuditService auditService;
    @Autowired UserAccountRepository accounts;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;

    record Client(MockHttpSession session, String header, String token, Long actorId, String username) {}
    String tag() { return "synthetic-" + UUID.randomUUID(); }
    String json(Map<String, Object> values) { return mapper.writeValueAsString(values); }

    Client csrf(MockHttpSession session, Long actorId, String username) throws Exception {
        var request = get("/api/v1/auth/csrf");
        if (session != null) request.session(session);
        MvcResult result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        JsonNode body = mapper.readTree(result.getResponse().getContentAsString());
        return new Client((MockHttpSession) result.getRequest().getSession(false), body.get("headerName").asString(),
                body.get("token").asString(), actorId, username);
    }
    Client login(String... roleNames) throws Exception {
        Set<Role> assigned = new HashSet<>();
        for (String role : roleNames) assigned.add(roles.findByName(role).orElseGet(() -> roles.saveAndFlush(new Role(role))));
        String username = tag(), password = UUID.randomUUID().toString();
        UserAccount account = accounts.saveAndFlush(new UserAccount(username, encoder.encode(password), true, assigned));
        Client initial = csrf(null, account.getId(), username);
        mvc.perform(write(initial, post("/api/v1/auth/login")).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", username).param("password", password)).andExpect(status().isOk());
        return csrf(initial.session(), account.getId(), username);
    }
    MockHttpServletRequestBuilder write(Client client, MockHttpServletRequestBuilder request) {
        return request.session(client.session()).header(client.header(), client.token());
    }
    MockHttpServletRequestBuilder body(Client client, MockHttpServletRequestBuilder request, String content) {
        return write(client, request).contentType(MediaType.APPLICATION_JSON).content(content);
    }
    long createSource(Client client, String content) throws Exception {
        MvcResult result = mvc.perform(body(client, post("/api/v1/sources"), content)).andExpect(status().isCreated())
                .andExpect(header().exists("Location")).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        assertTrue(result.getResponse().getHeader("Location").endsWith("/api/v1/sources/" + id));
        return id;
    }
    long source(Client client) throws Exception { return createSource(client, json(Map.of("title", tag()))); }
    long village(Client client) throws Exception {
        MvcResult result = mvc.perform(body(client, post("/api/v1/villages"), json(Map.of("nameAr", "قرية اختبار اصطناعية " + tag()))))
                .andExpect(status().isCreated()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
    String linkPath(long village, long source) { return "/api/v1/villages/" + village + "/sources/" + source; }
    long link(Client client, long village, long source, String citation) throws Exception {
        MvcResult result = mvc.perform(body(client, put(linkPath(village, source)), json(Map.of("citationDetails", citation))))
                .andExpect(status().isCreated()).andExpect(header().exists("Location")).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }
    List<AuditLog> actorEvents(Client client) {
        return audits.findAll().stream().filter(log -> client.actorId().equals(log.getActorUserId())).toList();
    }
    JsonNode auditPage(Client client, MockHttpServletRequestBuilder request) throws Exception {
        MvcResult result = mvc.perform(request.session(client.session())).andExpect(status().isOk()).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString());
    }
    void problem(MockHttpServletRequestBuilder request, int expected) throws Exception {
        mvc.perform(request).andExpect(status().is(expected)).andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.type").value("about:blank")).andExpect(jsonPath("$.status").value(expected))
                .andExpect(jsonPath("$.instance").isNotEmpty()).andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(not(containsString("org.hibernate"))));
    }

    @Test
    void fullSourceAndProvenanceLifecycleProducesExactlyOneEventPerMeaningfulChange() throws Exception {
        Client admin = login("ADMINISTRATOR");
        Instant start = Instant.now().minusSeconds(10);
        String title = "مصدر اختبار اصطناعي " + tag();
        long source = createSource(admin, json(Map.of("title", title, "sourceType", "book", "authorOrOrganization", "Synthetic author",
                "url", "https://example.invalid/synthetic", "publicationDate", "2099-01-01", "citationDetails", "Synthetic catalog entry")));
        long village = village(admin);
        long association = link(admin, village, source, "Synthetic page 10");
        mvc.perform(get("/api/v1/sources/{id}", source).session(admin.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value(title)).andExpect(jsonPath("$.publicationDate").value("2099-01-01"));
        mvc.perform(get("/api/v1/villages/{id}/sources", village).session(admin.session())).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(association)).andExpect(jsonPath("$[0].source.title").value(title));
        long count = audits.count();
        mvc.perform(body(admin, put(linkPath(village, source)), json(Map.of("citationDetails", "Synthetic page 10"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(association));
        assertEquals(count, audits.count());
        mvc.perform(body(admin, put(linkPath(village, source)), json(Map.of("citationDetails", "Synthetic page 11"))))
                .andExpect(status().isOk());
        mvc.perform(body(admin, put("/api/v1/sources/{id}", source), json(Map.of("title", title + " updated"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.url").value(nullValue()))
                .andExpect(jsonPath("$.sourceType").value(nullValue()));
        problem(write(admin, delete("/api/v1/sources/{id}", source)), 409);
        problem(write(admin, delete("/api/v1/villages/{id}", village)), 409);
        mvc.perform(write(admin, delete(linkPath(village, source)))).andExpect(status().isNoContent());
        assertTrue(sources.existsById(source)); assertTrue(villages.existsById(village));
        count = audits.count();
        mvc.perform(write(admin, delete(linkPath(village, source)))).andExpect(status().isNoContent());
        assertEquals(count, audits.count());
        mvc.perform(write(admin, delete("/api/v1/sources/{id}", source))).andExpect(status().isNoContent());
        mvc.perform(write(admin, delete("/api/v1/villages/{id}", village))).andExpect(status().isNoContent());
        assertFalse(sources.existsById(source)); assertFalse(villages.existsById(village));
        List<AuditLog> events = actorEvents(admin);
        assertEquals(8, events.size()); // source C/U/D, village C/D, link/metadata/unlink.
        assertEquals(1, events.stream().filter(e -> e.getEntityType().equals("VILLAGE_SOURCE") && e.getAction().equals("LINK")).count());
        assertTrue(events.stream().allMatch(e -> e.getOccurredAt().toInstant().isAfter(start)
                && e.getOccurredAt().toInstant().isBefore(Instant.now().plusSeconds(10))));
        JsonNode page = auditPage(admin, get("/api/v1/audit-logs").param("entityType", "VILLAGE_SOURCE")
                .param("entityId", Long.toString(association)).param("actorUserId", admin.actorId().toString()).param("sort", "id").param("direction", "asc"));
        assertEquals(3, page.get("totalElements").asInt());
        assertEquals("Synthetic page 10", page.get("content").get(1).get("changes").get("before").get("citationDetails").asString());
        assertEquals("Synthetic page 11", page.get("content").get(1).get("changes").get("after").get("citationDetails").asString());
        assertEquals(admin.username(), page.get("content").get(0).get("changes").get("actorUsername").asString());
        assertEquals(admin.actorId().longValue(), page.get("content").get(0).get("actorUserId").asLong());
        assertTrue(page.get("content").get(0).get("occurredAt").asString().endsWith("Z"));
    }

    @Test
    void villageBeforeAfterAndNoOpsUseSelectedBusinessFieldsAndNumericEquality() throws Exception {
        Client admin = login("ADMINISTRATOR");
        String name = tag();
        MvcResult created = mvc.perform(body(admin, post("/api/v1/villages"), json(Map.of("nameAr", name, "latitude", 1.0))))
                .andExpect(status().isCreated()).andReturn();
        long id = mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        long initialCount = audits.count();
        OffsetDateTime updatedAt = jdbc.queryForObject("select updated_at from villages where id=?", OffsetDateTime.class, id);
        mvc.perform(body(admin, put("/api/v1/villages/{id}", id), "{\"nameAr\":\"" + name + "\",\"latitude\":1.00}"))
                .andExpect(status().isOk());
        assertEquals(initialCount, audits.count());
        assertEquals(updatedAt, jdbc.queryForObject("select updated_at from villages where id=?", OffsetDateTime.class, id));
        mvc.perform(body(admin, put("/api/v1/villages/{id}", id), json(Map.of("nameAr", name + " changed"))))
                .andExpect(status().isOk());
        JsonNode page = auditPage(admin, get("/api/v1/audit-logs").param("entityType", "VILLAGE").param("entityId", Long.toString(id))
                .param("action", "UPDATE").param("actorUserId", admin.actorId().toString()));
        JsonNode changes = page.get("content").get(0).get("changes");
        assertEquals(name, changes.get("before").get("nameAr").asString());
        assertEquals(name + " changed", changes.get("after").get("nameAr").asString());
        assertTrue(changes.get("after").get("latitude").isNull());
        assertEquals(List.of("latitude", "nameAr"), mapper.convertValue(changes.get("changedFields"), List.class));
    }

    @Test
    void sourceNoOpsAndUrlOnlyChangesAreAuditedWithoutLeakingSignedUrlOrSessionData() throws Exception {
        Client loggedIn = login("ADMINISTRATOR");
        // Mock session counter IDs can collide with timestamps/business IDs in a substring assertion.
        // Retain real persisted authentication, but give this leakage fixture a realistic opaque ID.
        MockHttpSession opaqueSession = new MockHttpSession(null, "synthetic-session-" + UUID.randomUUID());
        Collections.list(loggedIn.session().getAttributeNames()).forEach(name ->
                opaqueSession.setAttribute(name, loggedIn.session().getAttribute(name)));
        Client admin = csrf(opaqueSession, loggedIn.actorId(), loggedIn.username());
        String title = tag(), signedToken = UUID.randomUUID().toString();
        long id = createSource(admin, json(Map.of("title", title, "url", "https://example.invalid/a?token=" + signedToken)));
        long count = audits.count();
        mvc.perform(body(admin, put("/api/v1/sources/{id}", id), json(Map.of("title", title,
                "url", "https://example.invalid/a?token=" + signedToken)))).andExpect(status().isOk());
        assertEquals(count, audits.count());
        mvc.perform(body(admin, put("/api/v1/sources/{id}", id), json(Map.of("title", title,
                "url", "https://example.invalid/b?token=" + signedToken)))).andExpect(status().isOk());
        MvcResult result = mvc.perform(get("/api/v1/audit-logs").session(admin.session()).param("entityType", "SOURCE")
                .param("entityId", Long.toString(id)).param("actorUserId", admin.actorId().toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2)).andReturn();
        String output = result.getResponse().getContentAsString();
        assertFalse(output.contains(signedToken)); assertFalse(output.contains(admin.token()));
        assertFalse(output.contains(admin.session().getId()));
        assertFalse(output.contains("\"sessionId\"")); assertFalse(output.contains("JSESSIONID"));
        assertFalse(output.contains("$2"));
        assertFalse(output.contains("password")); assertFalse(output.contains("Authorization"));
        JsonNode event = mapper.readTree(output).get("content").get(0);
        assertEquals(List.of("url"), mapper.convertValue(event.get("changes").get("changedFields"), List.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"title\":\" \"}", "{\"title\":\"synthetic\",\"sourceType\":\"invalid\"}",
            "{\"title\":\"synthetic\",\"url\":\"ftp://example.invalid/a\"}", "{\"title\":\"synthetic\",\"url\":\"/relative\"}",
            "{\"title\":\"synthetic\",\"url\":\"javascript:alert(1)\"}", "{\"title\":\"synthetic\",\"url\":\"https://user:secret@example.invalid/a\"}",
            "{\"title\":\"synthetic\",\"url\":\"https://example.invalid:99999/a\"}", "{\"title\":\"synthetic\",\"url\":\"\"}",
            "{\"title\":\"synthetic\",\"publicationDate\":\"not-a-date\"}", "{\"title\":\"synthetic\",\"actorUserId\":1}",
            "{\"title\":\"synthetic\",\"roles\":[\"ADMINISTRATOR\"]}", "{\"title\":\"synthetic\",\"id\":1}", "{\"title\":\"synthetic\",\"createdAt\":\"2020-01-01\"}"})
    void invalidSourceInputsDoNotWriteSourcesOrSuccessfulAudit(String content) throws Exception {
        Client admin = login("ADMINISTRATOR");
        long sourceCount = sources.count(), auditCount = audits.count();
        problem(body(admin, post("/api/v1/sources"), content), 400);
        assertEquals(sourceCount, sources.count()); assertEquals(auditCount, audits.count());
    }

    @Test
    void sourceSearchIsDatabasePagedFilteredLiteralAndTitlesUrlsAreNotUnique() throws Exception {
        Client admin = login("ADMINISTRATOR");
        String term = tag();
        String request = json(Map.of("title", "مصدر اصطناعي " + term + "%_\\", "sourceType", "book",
                "authorOrOrganization", "MiXeD " + term, "url", "https://example.invalid/duplicate"));
        long first = createSource(admin, request), second = createSource(admin, request);
        createSource(admin, json(Map.of("title", term, "sourceType", "other")));
        mvc.perform(get("/api/v1/sources").session(admin.session()).param("q", term + "%_\\").param("sourceType", "book")
                .param("sort", "title").param("direction", "desc").param("size", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(first))
                .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.first").value(true)).andExpect(jsonPath("$.last").value(false));
        mvc.perform(get("/api/v1/sources").session(admin.session()).param("q", term).param("sourceType", "book")
                .param("sort", "title").param("direction", "desc").param("size", "1").param("page", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(second));
        mvc.perform(get("/api/v1/sources").session(admin.session()).param("q", "mixed " + term))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(get("/api/v1/sources").session(admin.session()).param("q", tag()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/v1/sources").session(admin.session()).param("q", term).param("page", "99"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").isEmpty()).andExpect(jsonPath("$.totalElements").value(3));
        createSource(admin, json(Map.of("title", "اختبار اصطناعي " + "س".repeat(600))));
    }

    @ParameterizedTest
    @CsvSource({"page,-1", "size,0", "size,101", "size,no", "sort,passwordHash", "direction,DESC", "sourceType,unknown"})
    void invalidSourceSearchInputsAre400(String field, String value) throws Exception {
        Client admin = login("ADMINISTRATOR");
        problem(get("/api/v1/sources").session(admin.session()).param(field, value), 400);
    }

    @Test
    void missingResourcesAndUnknownLinkFieldsHaveNoSuccessfulEvent() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long source = source(admin), village = village(admin), count = audits.count();
        problem(get("/api/v1/sources/{id}", Long.MAX_VALUE).session(admin.session()), 404);
        problem(body(admin, put("/api/v1/sources/{id}", Long.MAX_VALUE), json(Map.of("title", tag()))), 404);
        problem(write(admin, delete("/api/v1/sources/{id}", Long.MAX_VALUE)), 404);
        problem(get("/api/v1/villages/{id}/sources", Long.MAX_VALUE).session(admin.session()), 404);
        problem(body(admin, put(linkPath(Long.MAX_VALUE, source)), "{}"), 404);
        problem(body(admin, put(linkPath(village, Long.MAX_VALUE)), "{}"), 404);
        problem(write(admin, delete(linkPath(village, Long.MAX_VALUE))), 404);
        problem(body(admin, put(linkPath(village, source)), "{\"verified\":true,\"actorUserId\":1}"), 400);
        assertEquals(count, audits.count()); assertEquals(0, links.findByVillageIdOrderBySourceIdAsc(village).size());
    }

    @Test
    void concurrentIdenticalPutsCreateOneLinkAndOneAuditWithIdempotentResponses() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long source = source(admin), village = village(admin), count = audits.count();
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try {
            java.util.concurrent.Callable<Integer> request = () -> {
                start.await();
                return mvc.perform(body(admin, put(linkPath(village, source)), "{\"citationDetails\":\"Synthetic parallel citation\"}"))
                        .andReturn().getResponse().getStatus();
            };
            var first = pool.submit(request); var second = pool.submit(request); start.countDown();
            List<Integer> statuses = new ArrayList<>(List.of(first.get(20, java.util.concurrent.TimeUnit.SECONDS),
                    second.get(20, java.util.concurrent.TimeUnit.SECONDS)));
            Collections.sort(statuses); assertEquals(List.of(200, 201), statuses);
            assertEquals(1, links.findByVillageIdOrderBySourceIdAsc(village).size());
            assertEquals(count + 1, audits.count());
        } finally { pool.shutdownNow(); }
    }

    @ParameterizedTest
    @ValueSource(strings = {"population_records", "history_entries", "heritage_items"})
    void oldSourceForeignKeysBlockDeletionWithoutAuditOrDataLoss(String table) throws Exception {
        Client admin = login("ADMINISTRATOR");
        long source = source(admin), village = village(admin), count = audits.count();
        switch (table) {
            case "population_records" -> jdbc.update("insert into population_records(village_id,source_id,population_value,reference_year) values (?,?,0,2026)", village, source);
            case "history_entries" -> jdbc.update("insert into history_entries(village_id,source_id,description) values (?,?,?)", village, source, "Synthetic test");
            case "heritage_items" -> jdbc.update("insert into heritage_items(village_id,source_id,name) values (?,?,?)", village, source, "Synthetic test");
            default -> throw new IllegalArgumentException("Unknown fixture");
        }
        problem(write(admin, delete("/api/v1/sources/{id}", source)), 409);
        assertTrue(sources.existsById(source)); assertEquals(count, audits.count());
        assertEquals(1L, jdbc.queryForObject("select count(*) from " + table + " where source_id=?", Long.class, source));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CONTRIBUTOR", "VERIFIER", "NONE"})
    void nonAdministratorsCannotReadPrivateMetadataAuditOrMutateAndCannotBypassServiceGuards(String role) throws Exception {
        Client admin = login("ADMINISTRATOR"), client = role.equals("NONE") ? login() : login(role);
        long source = source(admin), village = village(admin), count = audits.count();
        for (String path : List.of("/api/v1/sources", "/api/v1/sources/" + source, "/api/v1/villages/" + village + "/sources", "/api/v1/audit-logs"))
            problem(get(path).session(client.session()), 403);
        for (var request : List.of(post("/api/v1/sources"), put("/api/v1/sources/" + source), delete("/api/v1/sources/" + source),
                put(linkPath(village, source)), delete(linkPath(village, source))))
            problem(body(client, request, json(Map.of("title", "Synthetic overwrite"))), 403);
        withActor(client, () -> {
            assertThrows(AccessDeniedException.class, () -> sourceService.get(source));
            assertThrows(AccessDeniedException.class, () -> sourceService.create(new SourceRequest("Synthetic", null, null, null, null, null)));
            assertThrows(AccessDeniedException.class, () -> sourceService.delete(source));
            assertThrows(AccessDeniedException.class, () -> linkService.link(village, source, new VillageSourceRequest(null)));
            assertThrows(AccessDeniedException.class, () -> linkService.list(village));
            assertThrows(AccessDeniedException.class, () -> auditService.search(new AuditSearch(null,null,null,null,null,null,null,null,null,null)));
        });
        assertEquals(count, audits.count()); assertTrue(sources.existsById(source));
        assertTrue(links.findByVillageIdOrderBySourceIdAsc(village).isEmpty());
    }

    @Test
    void anonymousAccessCsrfAndNoAuditMutationApiRemainProtected() throws Exception {
        Client admin = login("ADMINISTRATOR"), anonymous = csrf(null, null, null);
        long source = source(admin), village = village(admin), count = audits.count();
        for (String path : List.of("/api/v1/sources", "/api/v1/sources/" + source, "/api/v1/villages/" + village + "/sources", "/api/v1/audit-logs"))
            problem(get(path), 401);
        problem(body(anonymous, post("/api/v1/sources"), json(Map.of("title", tag()))), 401);
        for (var request : List.of(post("/api/v1/sources"), put("/api/v1/sources/" + source), delete("/api/v1/sources/" + source),
                put(linkPath(village, source)), delete(linkPath(village, source))))
            problem(request.session(admin.session()).contentType(MediaType.APPLICATION_JSON).content("{}"), 403);
        for (var request : List.of(post("/api/v1/audit-logs"), put("/api/v1/audit-logs/1"), delete("/api/v1/audit-logs/1")))
            problem(body(admin, request, "{}"), 403);
        assertEquals(count, audits.count());
    }

    void withActor(Client client, Runnable action) {
        SecurityContext previous = SecurityContextHolder.getContext();
        try {
            SecurityContextHolder.setContext((SecurityContext) client.session().getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY));
            action.run();
        } finally { SecurityContextHolder.setContext(previous); }
    }

    @Test
    void immediateAuditFailureRollsBackBusinessUpdatesDeletesAndLinkChanges() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long source = source(admin), village = village(admin), count = audits.count();
        String originalTitle = sources.findById(source).orElseThrow().getTitle();
        jdbc.execute("CREATE FUNCTION reject_test_audit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'Synthetic audit failure'; END $$");
        jdbc.execute("CREATE TRIGGER reject_test_audit BEFORE INSERT ON audit_logs FOR EACH ROW EXECUTE FUNCTION reject_test_audit()");
        try {
            long beforeSources = sources.count(), beforeVillages = villages.count();
            problem(body(admin, post("/api/v1/sources"), json(Map.of("title", tag()))), 500);
            problem(body(admin, post("/api/v1/villages"), json(Map.of("nameAr", tag()))), 500);
            problem(body(admin, put("/api/v1/sources/{id}", source), json(Map.of("title", tag()))), 500);
            problem(body(admin, put("/api/v1/villages/{id}", village), json(Map.of("nameAr", tag()))), 500);
            problem(body(admin, put(linkPath(village, source)), "{}"), 500);
            problem(write(admin, delete("/api/v1/sources/{id}", source)), 500);
            problem(write(admin, delete("/api/v1/villages/{id}", village)), 500);
            assertEquals(beforeSources, sources.count()); assertEquals(beforeVillages, villages.count());
            assertEquals(originalTitle, sources.findById(source).orElseThrow().getTitle());
            assertEquals(count, audits.count()); assertTrue(links.findByVillageIdOrderBySourceIdAsc(village).isEmpty());
        } finally { jdbc.execute("DROP TRIGGER reject_test_audit ON audit_logs"); jdbc.execute("DROP FUNCTION reject_test_audit()"); }
        long association = link(admin, village, source, "Synthetic original citation");
        count = audits.count();
        jdbc.execute("CREATE FUNCTION reject_test_audit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'Synthetic audit failure'; END $$");
        jdbc.execute("CREATE TRIGGER reject_test_audit BEFORE INSERT ON audit_logs FOR EACH ROW EXECUTE FUNCTION reject_test_audit()");
        try {
            problem(body(admin, put(linkPath(village, source)), "{\"citationDetails\":\"Synthetic changed citation\"}"), 500);
            problem(write(admin, delete(linkPath(village, source))), 500);
            assertEquals("Synthetic original citation", links.findById(association).orElseThrow().getCitationDetails());
            assertEquals(count, audits.count());
        } finally { jdbc.execute("DROP TRIGGER reject_test_audit ON audit_logs"); jdbc.execute("DROP FUNCTION reject_test_audit()"); }
    }

    @Test
    void commitTimeAuditFailureAndExplicitOuterRollbackLeaveNoSuccessfulMutationOrEvent() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long sourceCount = sources.count(), auditCount = audits.count();
        jdbc.execute("CREATE FUNCTION reject_test_audit_commit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'Synthetic deferred audit failure'; END $$");
        jdbc.execute("CREATE CONSTRAINT TRIGGER reject_test_audit_commit AFTER INSERT ON audit_logs DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION reject_test_audit_commit()");
        try { problem(body(admin, post("/api/v1/sources"), json(Map.of("title", tag()))), 500); }
        finally { jdbc.execute("DROP TRIGGER reject_test_audit_commit ON audit_logs"); jdbc.execute("DROP FUNCTION reject_test_audit_commit()"); }
        assertEquals(sourceCount, sources.count()); assertEquals(auditCount, audits.count());
        withActor(admin, () -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
            sourceService.create(new SourceRequest(tag(), null, null, null, null, null));
            status.setRollbackOnly();
        }));
        assertEquals(sourceCount, sources.count()); assertEquals(auditCount, audits.count());
    }

    @Test
    void auditIdentityDoesNotFollowAReusedUsername() throws Exception {
        Client admin = login("ADMINISTRATOR");
        jdbc.update("update users set username=? where id=?", tag(), admin.actorId());
        Role role = roles.findByName("ADMINISTRATOR").orElseThrow();
        UserAccount recreated = accounts.saveAndFlush(new UserAccount(admin.username(), encoder.encode(UUID.randomUUID().toString()), true, Set.of(role)));
        long source = source(admin);
        AuditLog event = actorEvents(admin).stream().filter(e -> e.getEntityId().equals(source) && e.getEntityType().equals("SOURCE")).findFirst().orElseThrow();
        assertEquals(admin.actorId(), event.getActorUserId()); assertNotEquals(recreated.getId(), event.getActorUserId());
    }

    @Test
    void auditFilteringPaginationAndLegacySummaryMetadataAreStable() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long source = source(admin);
        mvc.perform(body(admin, put("/api/v1/sources/{id}", source), json(Map.of("title", tag())))).andExpect(status().isOk());
        mvc.perform(write(admin, delete("/api/v1/sources/{id}", source))).andExpect(status().isNoContent());
        JsonNode page = auditPage(admin, get("/api/v1/audit-logs").param("entityType", "SOURCE").param("entityId", Long.toString(source))
                .param("actorUserId", admin.actorId().toString()).param("size", "1").param("sort", "id").param("direction", "asc"));
        assertEquals(3, page.get("totalElements").asInt()); assertEquals(3, page.get("totalPages").asInt());
        assertEquals("CREATE", page.get("content").get(0).get("action").asString());
        JsonNode updates = auditPage(admin, get("/api/v1/audit-logs").param("entityType", "SOURCE").param("entityId", Long.toString(source))
                .param("actorUserId", admin.actorId().toString()).param("action", "UPDATE")
                .param("from", OffsetDateTime.now(ZoneOffset.UTC).minusDays(1).toString()).param("to", OffsetDateTime.now(ZoneOffset.UTC).plusDays(1).toString()));
        assertEquals(1, updates.get("totalElements").asInt());
        JsonNode empty = auditPage(admin, get("/api/v1/audit-logs").param("actorUserId", admin.actorId().toString()).param("page", "99"));
        assertEquals(0, empty.get("content").size()); assertEquals(3, empty.get("totalElements").asInt());
        jdbc.update("insert into audit_logs(actor_user_id,entity_type,action,change_summary) values (?,'LEGACY','IMPORT','Legacy unstructured summary')", admin.actorId());
        JsonNode legacy = auditPage(admin, get("/api/v1/audit-logs").param("actorUserId", admin.actorId().toString()).param("sort", "id").param("direction", "desc"));
        assertEquals("LEGACY", legacy.get("content").get(0).get("entityType").asString());
        assertTrue(legacy.get("content").get(0).get("changes").isNull());
    }

    @ParameterizedTest
    @CsvSource({"entityType,UNKNOWN", "entityId,0", "actorUserId,no", "action,INVALID", "page,-1", "size,101", "sort,password", "direction,DESC", "from,not-a-date"})
    void invalidAuditFiltersAre400(String field, String value) throws Exception {
        Client admin = login("ADMINISTRATOR");
        problem(get("/api/v1/audit-logs").session(admin.session()).param(field, value), 400);
    }

    @Test
    void invalidOffsetsAndTimeRangesAre400() throws Exception {
        Client admin = login("ADMINISTRATOR");
        problem(get("/api/v1/audit-logs").session(admin.session()).param("from", "2026-12-01T00:00:00Z").param("to", "2026-01-01T00:00:00Z"), 400);
        problem(get("/api/v1/audit-logs").session(admin.session()).param("page", "2147483647").param("size", "100"), 400);
        problem(get("/api/v1/sources").session(admin.session()).param("page", "2147483647").param("size", "100"), 400);
    }

    @Test
    void databaseUniquenessAndCitationNullReplacementPreserveIdempotency() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long source = source(admin), village = village(admin);
        long association = link(admin, village, source, "Synthetic citation");
        long count = audits.count();
        assertThrows(org.springframework.dao.DataIntegrityViolationException.class,
                () -> jdbc.update("insert into village_sources(village_id,source_id) values (?,?)", village, source));
        assertEquals(count, audits.count());
        mvc.perform(body(admin, put(linkPath(village, source)), "{}")).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(association)).andExpect(jsonPath("$.citationDetails").value(nullValue()));
        assertEquals(count + 1, audits.count());
        mvc.perform(body(admin, put(linkPath(village, source)), "{}")).andExpect(status().isOk());
        assertEquals(count + 1, audits.count());
        assertEquals(1, links.findByVillageIdOrderBySourceIdAsc(village).size());
    }

    @Test
    void concurrentReferenceCommitBlocksSourceDeletionWithoutAuditOrDataLoss() throws Exception {
        Client admin = login("ADMINISTRATOR");
        long source = source(admin), village = village(admin), count = audits.count();
        var inserted = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var reference = pool.submit(() -> new TransactionTemplate(transactions).executeWithoutResult(status -> {
                jdbc.update("insert into village_sources(village_id,source_id,citation_details) values (?,?,?)", village, source, "Synthetic concurrent fixture");
                inserted.countDown();
                try { if (!release.await(10, java.util.concurrent.TimeUnit.SECONDS)) throw new IllegalStateException("Fixture timeout"); }
                catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new IllegalStateException("Fixture interrupted"); }
            }));
            assertTrue(inserted.await(10, java.util.concurrent.TimeUnit.SECONDS));
            var deletion = pool.submit(() -> mvc.perform(write(admin, delete("/api/v1/sources/{id}", source))).andReturn());
            release.countDown();
            reference.get(15, java.util.concurrent.TimeUnit.SECONDS);
            assertEquals(409, deletion.get(15, java.util.concurrent.TimeUnit.SECONDS).getResponse().getStatus());
            assertTrue(sources.existsById(source)); assertEquals(count, audits.count());
            assertTrue(links.findByVillageIdAndSourceId(village, source).isPresent());
        } finally { release.countDown(); pool.shutdownNow(); }
    }

    @Test
    void auditRecordingRequiresAnExistingBusinessTransaction() {
        long count = audits.count();
        assertThrows(org.springframework.transaction.IllegalTransactionStateException.class, () ->
                auditService.record(AuditLog.Target.SOURCE, 1L, AuditLog.Action.CREATE, null, Map.of("title", "Synthetic")));
        assertEquals(count, audits.count());
    }
}
