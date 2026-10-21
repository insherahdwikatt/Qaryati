package com.qaryati.population;

import com.qaryati.audit.AuditRepository;
import com.qaryati.source.SourceReferenceService;
import com.qaryati.user.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import org.junit.jupiter.api.*;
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

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@AutoConfigureMockMvc
@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PopulationWorkflowTest {
    @Container @ServiceConnection static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserAccountRepository accounts;
    @Autowired RoleRepository roles;
    @Autowired PasswordEncoder encoder;
    @Autowired PopulationRepository records;
    @Autowired PopulationService service;
    @Autowired SourceReferenceService references;
    @Autowired AuditRepository audits;
    @Autowired JdbcTemplate jdbc;
    @Autowired PlatformTransactionManager transactions;
    record Client(MockHttpSession session, String header, String token, Long id) {}
    record Fixture(long village, long source, long otherSource) {}
    Client contributor, other, reviewer, reviewer2, admin, both, roleless;
    String tag() { return "p7-" + UUID.randomUUID(); }
    String json(Object value) { return mapper.writeValueAsString(value); }
    Client csrf(MockHttpSession session, Long id) throws Exception {
        var request = get("/api/v1/auth/csrf"); if (session != null) request.session(session);
        var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
        var body = mapper.readTree(result.getResponse().getContentAsString());
        return new Client((MockHttpSession) result.getRequest().getSession(false), body.get("headerName").asString(), body.get("token").asString(), id);
    }
    Client login(String... names) throws Exception {
        Set<Role> assigned = new HashSet<>();
        for (String name : names) assigned.add(roles.findByName(name).orElseGet(() -> roles.saveAndFlush(new Role(name))));
        String username = tag(), password = UUID.randomUUID().toString();
        var account = accounts.saveAndFlush(new UserAccount(username, encoder.encode(password), true, assigned));
        Client initial = csrf(null, account.getId());
        mvc.perform(write(initial, post("/api/v1/auth/login")).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", username).param("password", password)).andExpect(status().isOk());
        return csrf(initial.session(), account.getId());
    }
    @BeforeAll void authenticate() throws Exception {
        contributor = login("CONTRIBUTOR"); other = login("CONTRIBUTOR"); reviewer = login("VERIFIER");
        reviewer2 = login("VERIFIER"); admin = login("ADMINISTRATOR"); both = login("CONTRIBUTOR", "VERIFIER"); roleless = login();
    }
    MockHttpServletRequestBuilder write(Client client, MockHttpServletRequestBuilder request) {
        return request.session(client.session()).header(client.header(), client.token());
    }
    MockHttpServletRequestBuilder body(Client client, MockHttpServletRequestBuilder request, Object body) {
        return write(client, request).contentType(MediaType.APPLICATION_JSON).content(json(body));
    }
    JsonNode result(MockHttpServletRequestBuilder request, int status) throws Exception {
        var result = mvc.perform(request).andExpect(status().is(status)).andReturn();
        return mapper.readTree(result.getResponse().getContentAsString());
    }
    void problem(MockHttpServletRequestBuilder request, int code) throws Exception {
        mvc.perform(request).andExpect(status().is(code)).andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(code)).andExpect(jsonPath("$.trace").doesNotExist());
    }
    Fixture fixture() throws Exception {
        long village = result(body(admin, post("/api/v1/villages"), Map.of("nameAr", tag())), 201).get("id").asLong();
        long source = result(body(admin, post("/api/v1/sources"), Map.of("title", tag(), "url", "https://example.invalid/private?token=hidden", "authorOrOrganization", "Private author")), 201).get("id").asLong();
        long otherSource = result(body(admin, post("/api/v1/sources"), Map.of("title", tag())), 201).get("id").asLong();
        return new Fixture(village, source, otherSource);
    }
    String path(Fixture f) { return "/api/v1/villages/" + f.village() + "/population-records"; }
    Map<String, Object> claim(long source, int year, long value) {
        return new LinkedHashMap<>(Map.of("sourceId", source, "referenceYear", year, "populationValue", value,
                "comparisonContext", "Total usual residents, documented village boundary A", "citationDetails", "Page 4", "notes", "Private methodology"));
    }
    JsonNode create(Fixture f, Client actor, long source, int year, long value) throws Exception {
        var result = mvc.perform(body(actor, post(path(f)), claim(source, year, value))).andExpect(status().isCreated())
                .andExpect(header().exists("Location")).andReturn();
        var node = mapper.readTree(result.getResponse().getContentAsString());
        assertTrue(result.getResponse().getHeader("Location").endsWith(path(f) + "/" + node.get("id").asLong()));
        return node;
    }
    JsonNode review(Fixture f, JsonNode record, Client actor, String decision) throws Exception {
        return result(body(actor, post(path(f) + "/" + record.get("id").asLong() + "/review"),
                Map.of("expectedVersion", record.get("version").asLong(), "decision", decision, "reason", "Internal review note")), 200);
    }
    long populationEvents() { return audits.findAll().stream().filter(e -> e.getEntityType().equals("POPULATION_RECORD")).count(); }

    @Test void differentYearsAndCompetingSourcesPreserveEvidenceAndPrivatePublicProjections() throws Exception {
        Fixture f = fixture(); JsonNode first = create(f, contributor, f.source(), 2000, 100);
        JsonNode later = create(f, contributor, f.source(), 2001, 120);
        JsonNode competing = create(f, other, f.otherSource(), 2000, 105);
        assertEquals(contributor.id(), first.get("createdBy").asLong()); assertEquals("PENDING", first.get("status").asString());
        assertEquals(0, result(get(path(f)), 200).get("totalElements").asInt());
        assertEquals(2, result(get(path(f)).session(contributor.session()), 200).get("totalElements").asInt());
        assertEquals(3, result(get(path(f)).session(reviewer.session()), 200).get("totalElements").asInt());
        long id = first.get("id").asLong();
        problem(get(path(f) + "/" + id), 404); problem(get(path(f) + "/" + id + "/conflicts"), 404);
        assertEquals(1, result(get(path(f) + "/" + id + "/conflicts").session(reviewer.session()), 200).get("alternatives").get("totalElements").asInt());
        first = review(f, first, reviewer, "APPROVE");
        assertEquals(0, result(get(path(f) + "/" + id + "/conflicts"), 200).get("alternatives").get("totalElements").asInt());
        review(f, later, reviewer, "REJECT"); review(f, competing, admin, "APPROVE");
        JsonNode publicPage = result(get(path(f)), 200); assertEquals(2, publicPage.get("totalElements").asInt());
        for (JsonNode node : publicPage.get("content")) {
            for (String secret : List.of("notes", "decisionReason", "createdBy", "reviewedBy", "reviewedAt", "version")) assertFalse(node.has(secret));
            assertFalse(node.get("source").has("url")); assertFalse(node.get("source").has("authorOrOrganization"));
            assertEquals("APPROVED", node.get("status").asString());
        }
        assertEquals(1, result(get(path(f) + "/" + id + "/conflicts"), 200).get("alternatives").get("totalElements").asInt());
        problem(get(path(f) + "/" + later.get("id").asLong()), 404);
        problem(get(path(f) + "/" + later.get("id").asLong() + "/conflicts"), 404);
        assertEquals(0, result(get(path(f)).param("status", "REJECTED"), 200).get("totalElements").asInt());
        assertEquals(0, result(get(path(f)).param("status", "PENDING"), 200).get("totalElements").asInt());
        JsonNode event = result(get("/api/v1/audit-logs").session(admin.session()).param("entityType", "POPULATION_RECORD")
                .param("entityId", Long.toString(id)).param("action", "APPROVE"), 200).get("content").get(0);
        assertEquals(reviewer.id(), event.get("actorUserId").asLong());
        assertEquals("PENDING", event.get("changes").get("before").get("status").asString());
        assertEquals("APPROVED", event.get("changes").get("after").get("status").asString());
        assertNotNull(OffsetDateTime.parse(event.get("occurredAt").asString()));
        assertEquals(ZoneOffset.UTC, OffsetDateTime.parse(event.get("occurredAt").asString()).getOffset());
        assertFalse(event.toString().contains("Private methodology"));
    }

    @Test void incomparableContextDatesYearsAndEqualCountsAreNotConflicts() throws Exception {
        Fixture f = fixture(); JsonNode anchor = create(f, contributor, f.source(), 2000, 100);
        create(f, other, f.otherSource(), 2001, 200); // separate year
        var otherContext = claim(f.otherSource(), 2000, 300); otherContext.put("comparisonContext", "Households, historical boundary B");
        result(body(other, post(path(f)), otherContext), 201);
        var dated = claim(f.otherSource(), 2000, 400); dated.put("referenceDate", "2000-03-04");
        result(body(other, post(path(f)), dated), 201);
        create(f, other, f.otherSource(), 2000, 100); // same value is corroboration
        assertEquals(0, result(get(path(f) + "/" + anchor.get("id").asLong() + "/conflicts").session(reviewer.session()), 200).get("alternatives").get("totalElements").asInt());
    }

    @Test void pendingEditsNoOpsStaleVersionsAndReviewedImmutability() throws Exception {
        Fixture f = fixture(); JsonNode record = create(f, contributor, f.source(), 2000, 100); long id = record.get("id").asLong();
        long events = populationEvents();
        var edit = new LinkedHashMap<String, Object>(Map.of("expectedVersion", 0, "claim", claim(f.source(), 2000, 100)));
        assertEquals(0, result(body(contributor, put(path(f) + "/" + id), edit), 200).get("version").asInt());
        assertEquals(events, populationEvents());
        var noteOnly = claim(f.source(), 2000, 100); noteOnly.put("notes", "Changed private methodology"); edit.put("claim", noteOnly);
        record = result(body(contributor, put(path(f) + "/" + id), edit), 200);
        assertEquals(1, record.get("version").asInt()); assertEquals(events + 1, populationEvents());
        problem(body(contributor, put(path(f) + "/" + id), edit), 409);
        problem(body(reviewer, post(path(f) + "/" + id + "/review"), Map.of("expectedVersion", 0, "decision", "APPROVE")), 409);
        record = review(f, record, reviewer, "APPROVE"); edit.put("expectedVersion", record.get("version").asLong());
        problem(body(contributor, put(path(f) + "/" + id), edit), 409);
        problem(body(reviewer, post(path(f) + "/" + id + "/review"), Map.of("expectedVersion", record.get("version").asLong(), "decision", "APPROVE")), 409);
        assertEquals(events + 2, populationEvents());
    }

    @Test void reviewedCorrectionsRetainOriginalAndMustBeReviewedAgain() throws Exception {
        Fixture f = fixture(); JsonNode record = review(f, create(f, contributor, f.source(), 2000, 100), reviewer, "APPROVE");
        long id = record.get("id").asLong(); long version = record.get("version").asLong();
        Map<String, Object> correction = Map.of("expectedVersion", version, "populationValue", 101, "citationDetails", "Corrected page 5");
        problem(body(other, post(path(f) + "/" + id + "/corrections"), correction), 403);
        problem(body(contributor, post(path(f) + "/" + id + "/corrections"), Map.of("expectedVersion", 0, "populationValue", 101)), 409);
        JsonNode next = result(body(contributor, post(path(f) + "/" + id + "/corrections"), correction), 201);
        assertEquals(1, next.get("revision").asInt()); assertEquals(id, next.get("supersedesId").asLong()); assertEquals("PENDING", next.get("status").asString());
        problem(body(contributor, post(path(f) + "/" + id + "/corrections"), correction), 409);
        assertEquals(1, result(get(path(f)), 200).get("totalElements").asInt());
        var changedIdentity = claim(f.otherSource(), 2000, 102);
        problem(body(contributor, put(path(f) + "/" + next.get("id").asLong()), Map.of("expectedVersion", 0, "claim", changedIdentity)), 409);
        next = review(f, next, reviewer, "APPROVE");
        assertEquals(2, result(get(path(f)), 200).get("totalElements").asInt());
        assertEquals(100, result(get(path(f) + "/" + id), 200).get("populationValue").asInt());
        assertEquals(0, result(get(path(f) + "/" + id + "/conflicts"), 200).get("alternatives").get("totalElements").asInt()); // same-source revisions are lineage, not competing sources
        var events = result(get("/api/v1/audit-logs").session(admin.session()).param("entityType", "POPULATION_RECORD")
                .param("entityId", next.get("id").asString()).param("action", "CORRECT"), 200);
        assertEquals(1, events.get("totalElements").asInt());
    }

    @Test void rejectionRequiresReasonAndRejectedDataStaysPrivateIncludingCorrections() throws Exception {
        Fixture f = fixture(); JsonNode pending = create(f, contributor, f.source(), 2000, 100); long id = pending.get("id").asLong();
        for (String reason : List.of("", "   ")) problem(body(reviewer, post(path(f) + "/" + id + "/review"),
                Map.of("expectedVersion", 0, "decision", "REJECT", "reason", reason)), 400);
        problem(body(reviewer, post(path(f) + "/" + id + "/review"), Map.of("expectedVersion", 0, "decision", "REJECT")), 400);
        JsonNode rejected = review(f, pending, reviewer, "REJECT");
        assertEquals(reviewer.id(), rejected.get("reviewedBy").asLong()); assertNotNull(rejected.get("reviewedAt"));
        problem(get(path(f) + "/" + id).session(other.session()), 404);
        assertEquals("Internal review note", result(get(path(f) + "/" + id).session(contributor.session()), 200).get("decisionReason").asString());
        var next = result(body(contributor, post(path(f) + "/" + id + "/corrections"), Map.of("expectedVersion", 1, "populationValue", 99)), 201);
        assertEquals(0, result(get(path(f)), 200).get("totalElements").asInt());
        review(f, next, reviewer, "APPROVE");
        var publicCorrection = result(get(path(f) + "/" + next.get("id").asLong()), 200);
        assertTrue(publicCorrection.get("supersedesId").isNull()); // No reference to a hidden rejected predecessor.
        assertFalse(publicCorrection.has("decisionReason")); assertFalse(publicCorrection.has("notes"));
    }

    @Test void ownershipRolesCsrfAndSelfReviewAreEnforcedWithoutAdminBypass() throws Exception {
        Fixture f = fixture(); JsonNode pending = create(f, contributor, f.source(), 2000, 100); long id = pending.get("id").asLong();
        long events = populationEvents(); var change = Map.of("expectedVersion", 0, "claim", claim(f.source(), 2000, 101));
        for (Client actor : List.of(other, admin)) problem(body(actor, put(path(f) + "/" + id), change), 403);
        problem(body(reviewer, put(path(f) + "/" + id), change), 403);
        problem(body(contributor, post(path(f) + "/" + id + "/review"), Map.of("expectedVersion", 0, "decision", "APPROVE")), 403);
        for (Client actor : List.of(reviewer, roleless)) problem(body(actor, post(path(f)), claim(f.source(), 1999, 50)), 403);
        Client anonymous = csrf(null, null);
        problem(body(anonymous, post(path(f)), claim(f.source(), 1999, 50)), 401);
        problem(post(path(f)).session(contributor.session()).contentType(MediaType.APPLICATION_JSON).content(json(claim(f.source(), 1999, 50))), 403);
        problem(write(admin, delete(path(f) + "/" + id)), 403);
        assertEquals(events, populationEvents());
        for (Client actor : List.of(admin, both)) {
            JsonNode own = create(f, actor, f.source(), actor == admin ? 1997 : 1998, 50);
            problem(body(actor, post(path(f) + "/" + own.get("id").asLong() + "/review"), Map.of("expectedVersion", 0, "decision", "APPROVE")), 403);
        }
    }

    @Test void minimalSourceLookupDoesNotBroadenSourceManagementOrLeakMetadata() throws Exception {
        Fixture f = fixture();
        var lookup = result(get("/api/v1/source-references").session(contributor.session()).param("size", "100"), 200);
        assertTrue(lookup.get("totalElements").asInt() >= 2);
        for (JsonNode source : lookup.get("content")) assertEquals(Set.of("id", "title", "sourceType", "publicationDate"), mapper.convertValue(source, Map.class).keySet());
        problem(get("/api/v1/source-references"), 401); problem(get("/api/v1/source-references").session(roleless.session()), 403);
        problem(get("/api/v1/sources/" + f.source()).session(contributor.session()), 403);
        problem(body(contributor, put("/api/v1/sources/" + f.source()), Map.of("title", "No grant")), 403);
    }

    @ParameterizedTest
    @ValueSource(strings = {"negative", "overflow", "missingCount", "missingSource", "badSource", "missingTime", "futureYear", "futureDate", "inconsistent", "blankContext", "longContext", "privileged", "nullYearDate"})
    void invalidPopulationInputsLeaveNoBusinessOrAuditChange(String invalid) throws Exception {
        Fixture f = fixture(); var input = claim(f.source(), 2000, 100);
        switch (invalid) {
            case "negative" -> input.put("populationValue", -1);
            case "overflow" -> input.put("populationValue", "9223372036854775808");
            case "missingCount" -> input.remove("populationValue");
            case "missingSource" -> input.remove("sourceId");
            case "badSource" -> input.put("sourceId", -1);
            case "missingTime", "nullYearDate" -> input.remove("referenceYear");
            case "futureYear" -> input.put("referenceYear", Year.now(ZoneOffset.UTC).getValue() + 1);
            case "futureDate" -> { input.remove("referenceYear"); input.put("referenceDate", LocalDate.now(ZoneOffset.UTC).plusDays(1).toString()); }
            case "inconsistent" -> input.put("referenceDate", "2001-01-01");
            case "blankContext" -> input.put("comparisonContext", "  ");
            case "longContext" -> input.put("comparisonContext", "x".repeat(257));
            case "privileged" -> input.put("createdBy", admin.id());
        }
        long count = records.count(), events = populationEvents();
        problem(body(contributor, post(path(f)), input), 400);
        assertEquals(count, records.count()); assertEquals(events, populationEvents());
    }

    @Test void numericExtremesDateOnlyAndNoArbitraryYearLowerBound() throws Exception {
        Fixture f = fixture(); create(f, contributor, f.source(), Integer.MIN_VALUE, 0);
        create(f, contributor, f.source(), 0, Long.MAX_VALUE);
        var dated = claim(f.source(), 2000, 5); dated.remove("referenceYear"); dated.put("referenceDate", "1900-01-02");
        assertEquals(1900, result(body(contributor, post(path(f)), dated), 201).get("referenceYear").asInt());
    }

    @ParameterizedTest @CsvSource({"0000-01-02,-1", "-0001-01-02,-2", "-4712-01-01,-4713"})
    void bceDatesRespectTheExistingPostgresYearConsistencyConstraint(String date, int expectedYear) throws Exception {
        Fixture f = fixture(); var input = claim(f.source(), 2000, 1); input.remove("referenceYear"); input.put("referenceDate", date);
        var record = result(body(contributor, post(path(f)), input), 201);
        assertEquals(expectedYear, record.get("referenceYear").asInt()); assertEquals(date, record.get("referenceDate").asString());
        var wrongEra = claim(f.otherSource(), expectedYear + 1, 1); wrongEra.put("referenceDate", date);
        problem(body(contributor, post(path(f)), wrongEra), 400);
    }

    @Test void nestedAndMissingReferencesAreSafeAndDuplicatesAre409() throws Exception {
        Fixture f = fixture(), another = fixture(); JsonNode pending = create(f, contributor, f.source(), 2000, 100); long id = pending.get("id").asLong();
        long count = records.count(), events = populationEvents();
        problem(body(other, post(path(f)), claim(f.source(), 2000, 999)), 409);
        problem(body(contributor, post(path(f)), claim(Long.MAX_VALUE, 2000, 100)), 404);
        problem(body(contributor, post("/api/v1/villages/9223372036854775807/population-records"), claim(f.source(), 2000, 100)), 404);
        problem(get("/api/v1/villages/9223372036854775807/population-records"), 404);
        for (String suffix : List.of("", "/conflicts")) problem(get(path(another) + "/" + id + suffix).session(reviewer.session()), 404);
        problem(body(contributor, put(path(another) + "/" + id), Map.of("expectedVersion", 0, "claim", claim(f.source(), 2000, 100))), 404);
        problem(body(reviewer, post(path(another) + "/" + id + "/review"), Map.of("expectedVersion", 0, "decision", "APPROVE")), 404);
        problem(body(contributor, post(path(another) + "/" + id + "/corrections"), Map.of("expectedVersion", 0, "populationValue", 101)), 404);
        assertEquals(count, records.count()); assertEquals(events, populationEvents());
    }

    @Test void pagingFilteringAndSortingAreDeterministicAndVisibilityPrecedesPagination() throws Exception {
        Fixture f = fixture(); JsonNode a = create(f, contributor, f.source(), 2000, 100);
        JsonNode b = create(f, other, f.otherSource(), 2000, 101); create(f, contributor, f.source(), 2001, 102);
        review(f, a, reviewer, "APPROVE"); review(f, b, reviewer, "APPROVE");
        var first = result(get(path(f)).param("size", "1").param("year", "2000"), 200);
        var second = result(get(path(f)).param("size", "1").param("year", "2000").param("page", "1"), 200);
        assertEquals(2, first.get("totalElements").asInt()); assertEquals(2, first.get("totalPages").asInt());
        assertNotEquals(first.get("content").get(0).get("id"), second.get("content").get(0).get("id"));
        assertEquals(1, result(get(path(f)).param("sourceId", Long.toString(f.source())), 200).get("totalElements").asInt());
        assertEquals(1, result(get(path(f)).session(reviewer.session()).param("status", "PENDING"), 200).get("totalElements").asInt());
        assertEquals(0, result(get(path(f)).param("page", "20"), 200).get("content").size());
        assertEquals(101, result(get(path(f)).param("sort", "populationValue").param("direction", "desc"), 200).get("content").get(0).get("populationValue").asInt());
    }

    @ParameterizedTest @CsvSource({"page,-1", "size,0", "size,101", "sort,status", "direction,sideways", "status,INVALID", "sourceId,0", "page,2147483647"})
    void invalidSearchParameters(String key, String value) throws Exception {
        Fixture f = fixture(); problem(get(path(f)).param(key, value), 400);
        problem(get(path(f) + "/1/conflicts").param(key, value), 400);
    }

    List<Integer> race(Callable<Integer> one, Callable<Integer> two) throws Exception {
        try (var executor = Executors.newFixedThreadPool(2)) {
            CountDownLatch ready = new CountDownLatch(2), start = new CountDownLatch(1);
            var a = executor.submit(() -> { ready.countDown(); start.await(); return one.call(); });
            var b = executor.submit(() -> { ready.countDown(); start.await(); return two.call(); });
            assertTrue(ready.await(10, TimeUnit.SECONDS)); start.countDown();
            var codes = new ArrayList<>(List.of(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS))); Collections.sort(codes); return codes;
        }
    }
    int code(MockHttpServletRequestBuilder request) throws Exception { return mvc.perform(request).andReturn().getResponse().getStatus(); }
    @Test void concurrentDuplicateCreatesYieldOneClaimOneEvent() throws Exception {
        Fixture f = fixture(); long events = populationEvents(), count = records.count();
        assertEquals(List.of(201, 409), race(() -> code(body(contributor, post(path(f)), claim(f.source(), 2000, 100))),
                () -> code(body(other, post(path(f)), claim(f.source(), 2000, 101)))));
        assertEquals(count + 1, records.count()); assertEquals(events + 1, populationEvents());
    }
    @Test void concurrentReviewsYieldOneDecisionOneEvent() throws Exception {
        Fixture f = fixture(); var pending = create(f, contributor, f.source(), 2000, 100); String endpoint = path(f) + "/" + pending.get("id").asLong() + "/review";
        long events = populationEvents();
        assertEquals(List.of(200, 409), race(() -> code(body(reviewer, post(endpoint), Map.of("expectedVersion", 0, "decision", "APPROVE"))),
                () -> code(body(reviewer2, post(endpoint), Map.of("expectedVersion", 0, "decision", "REJECT", "reason", "Different assessment")))));
        assertEquals(events + 1, populationEvents()); assertEquals(1, records.findById(pending.get("id").asLong()).orElseThrow().version);
    }
    @Test void concurrentEditAndReviewCannotApproveStaleContent() throws Exception {
        Fixture f = fixture(); var pending = create(f, contributor, f.source(), 2000, 100); String endpoint = path(f) + "/" + pending.get("id").asLong();
        long events = populationEvents();
        assertEquals(List.of(200, 409), race(() -> code(body(contributor, put(endpoint), Map.of("expectedVersion", 0, "claim", claim(f.source(), 2000, 101)))),
                () -> code(body(reviewer, post(endpoint + "/review"), Map.of("expectedVersion", 0, "decision", "APPROVE")))));
        var record = records.findById(pending.get("id").asLong()).orElseThrow();
        if ("APPROVED".equals(record.status)) assertEquals(100, record.populationValue); else assertEquals(101, record.populationValue);
        assertEquals(events + 1, populationEvents());
    }
    @Test void concurrentCorrectionsHaveOneSuccessor() throws Exception {
        Fixture f = fixture(); var reviewed = review(f, create(f, contributor, f.source(), 2000, 100), reviewer, "APPROVE");
        String endpoint = path(f) + "/" + reviewed.get("id").asLong() + "/corrections"; long events = populationEvents();
        assertEquals(List.of(201, 409), race(() -> code(body(contributor, post(endpoint), Map.of("expectedVersion", 1, "populationValue", 101))),
                () -> code(body(contributor, post(endpoint), Map.of("expectedVersion", 1, "populationValue", 102)))));
        assertEquals(events + 1, populationEvents());
    }

    @Test void populationDependenciesBlockSourceAndVillageDeletionWithoutDataLoss() throws Exception {
        Fixture f = fixture(); JsonNode record = create(f, contributor, f.source(), 2000, 100); long events = audits.count();
        problem(write(admin, delete("/api/v1/sources/" + f.source())), 409);
        problem(write(admin, delete("/api/v1/villages/" + f.village())), 409);
        assertEquals(events, audits.count()); assertTrue(records.existsById(record.get("id").asLong()));
    }

    <T> T as(Client client, Supplier<T> action) {
        var previous = SecurityContextHolder.getContext();
        try {
            SecurityContextHolder.setContext((SecurityContext) client.session().getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY));
            return action.get();
        } finally { SecurityContextHolder.setContext(previous); }
    }
    @Test void actualServiceProxiesEnforceRolesOwnershipAndValidation() throws Exception {
        Fixture f = fixture(); var pending = create(f, contributor, f.source(), 2000, 100); long id = pending.get("id").asLong();
        var request = new PopulationRequest(f.source(), 100L, 2000, null, "Total usual residents, documented village boundary A", null, null);
        as(reviewer, () -> { assertThrows(AccessDeniedException.class, () -> service.create(f.village(), request)); return null; });
        as(other, () -> { assertThrows(AccessDeniedException.class, () -> service.replace(f.village(), id, new PopulationEdit(0L, request))); return null; });
        as(contributor, () -> { assertThrows(AccessDeniedException.class, () -> service.review(f.village(), id, new ReviewRequest(0L, "APPROVE", null))); return null; });
        as(roleless, () -> { assertThrows(AccessDeniedException.class, () -> references.search(new com.qaryati.source.SourceSearch(null, null, null, null, null, null))); return null; });
        as(contributor, () -> { assertThrows(jakarta.validation.ConstraintViolationException.class,
                () -> service.create(f.village(), new PopulationRequest(f.source(), -1L, 2000, null, "Total residents A", null, null))); return null; });
        as(reviewer, () -> { assertThrows(jakarta.validation.ConstraintViolationException.class,
                () -> service.review(f.village(), id, new ReviewRequest(0L, "REJECT", "   "))); return null; });
    }

    @Test void editCollisionsMissingPreconditionsAndPrivilegedFieldsNeverMutate() throws Exception {
        Fixture f = fixture(); var first = create(f, contributor, f.source(), 2000, 100);
        create(f, contributor, f.otherSource(), 2000, 101); long id = first.get("id").asLong();
        long events = populationEvents();
        problem(body(contributor, put(path(f) + "/" + id), Map.of("expectedVersion", 0, "claim", claim(f.otherSource(), 2000, 102))), 409);
        problem(body(contributor, put(path(f) + "/" + id), Map.of("claim", claim(f.source(), 2000, 101))), 400);
        problem(body(reviewer, post(path(f) + "/" + id + "/review"), Map.of("decision", "APPROVE")), 400);
        problem(body(reviewer, post(path(f) + "/" + id + "/review"), Map.of("expectedVersion", 0, "decision", "PENDING")), 400);
        for (String field : List.of("status", "reviewedBy", "reviewedAt", "version", "supersedesId", "villageId", "workflowManaged")) {
            var spoof = claim(f.source(), 2002, 100); spoof.put(field, "forged"); problem(body(contributor, post(path(f)), spoof), 400);
        }
        assertEquals(events, populationEvents()); assertEquals(0, records.findById(id).orElseThrow().version);
        var approved = review(f, first, reviewer, "APPROVE");
        problem(body(contributor, post(path(f) + "/" + id + "/corrections"), Map.of("expectedVersion", approved.get("version").asLong(),
                "populationValue", 100, "citationDetails", "Page 4", "notes", "Private methodology")), 409);
    }

    @Test void explicitOuterRollbackLeavesNeitherClaimNorEvent() throws Exception {
        Fixture f = fixture(); long count = records.count(), events = populationEvents();
        as(contributor, () -> new TransactionTemplate(transactions).execute(status -> {
            service.create(f.village(), new PopulationRequest(f.source(), 100L, 2000, null, "Total residents A", null, null));
            status.setRollbackOnly(); return null;
        }));
        assertEquals(count, records.count()); assertEquals(events, populationEvents());
    }

    @ParameterizedTest @ValueSource(booleans = {false, true})
    void auditFailureAtFlushOrCommitRollsBackCreateEditReviewAndCorrection(boolean deferred) throws Exception {
        Fixture f = fixture(); JsonNode pending = create(f, contributor, f.source(), 2000, 100);
        JsonNode reviewed = review(f, create(f, contributor, f.source(), 2001, 110), reviewer, "APPROVE");
        long count = records.count(), events = populationEvents(); long id = pending.get("id").asLong();
        jdbc.execute("CREATE FUNCTION p7_reject_audit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.entity_type = 'POPULATION_RECORD' THEN RAISE EXCEPTION 'synthetic audit failure'; END IF; RETURN NEW; END $$");
        jdbc.execute((deferred ? "CREATE CONSTRAINT TRIGGER p7_reject_audit AFTER INSERT ON audit_logs DEFERRABLE INITIALLY DEFERRED" : "CREATE TRIGGER p7_reject_audit BEFORE INSERT ON audit_logs")
                + " FOR EACH ROW EXECUTE FUNCTION p7_reject_audit()");
        try {
            problem(body(contributor, post(path(f)), claim(f.source(), 2002, 120)), 500);
            problem(body(contributor, put(path(f) + "/" + id), Map.of("expectedVersion", 0, "claim", claim(f.source(), 2000, 101))), 500);
            problem(body(reviewer, post(path(f) + "/" + id + "/review"), Map.of("expectedVersion", 0, "decision", "APPROVE")), 500);
            problem(body(contributor, post(path(f) + "/" + reviewed.get("id").asLong() + "/corrections"), Map.of("expectedVersion", 1, "populationValue", 111)), 500);
        } finally { jdbc.execute("DROP TRIGGER p7_reject_audit ON audit_logs"); jdbc.execute("DROP FUNCTION p7_reject_audit()"); }
        assertEquals(count, records.count()); assertEquals(events, populationEvents());
        var unchanged = records.findById(id).orElseThrow(); assertEquals(100, unchanged.populationValue); assertEquals("PENDING", unchanged.status); assertEquals(0, unchanged.version);
        assertFalse(records.existsBySupersedesId(reviewed.get("id").asLong()));
    }

    @Test void legacyRowsArePrivateAndCannotBeApprovedWithInventedAttribution() throws Exception {
        Fixture f = fixture(); Long id = jdbc.queryForObject("INSERT INTO population_records(village_id,source_id,population_value,reference_year,verification_status) VALUES (?,?,100,1900,'LEGACY_UNREVIEWED') RETURNING id", Long.class, f.village(), f.source());
        problem(get(path(f) + "/" + id), 404);
        assertEquals(0, result(get(path(f)), 200).get("totalElements").asInt());
        JsonNode legacy = result(get(path(f) + "/" + id).session(reviewer.session()), 200);
        assertTrue(legacy.get("createdBy").isNull()); assertFalse(legacy.get("workflowManaged").asBoolean());
        problem(body(reviewer, post(path(f) + "/" + id + "/review"), Map.of("expectedVersion", 0, "decision", "APPROVE")), 409);
    }
}