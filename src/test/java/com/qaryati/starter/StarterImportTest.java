package com.qaryati.starter;

import com.qaryati.user.AccountProvisioner;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Transactional
class StarterImportTest {
    @Container @ServiceConnection static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
    @Autowired StarterImportCommand command;
    @Autowired StarterImportService service;
    @Autowired StarterDatasetLoader loader;
    @Autowired AccountProvisioner provisioner;
    @Autowired JdbcTemplate jdbc;
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired org.springframework.security.core.userdetails.UserDetailsService users;
    @Autowired org.springframework.security.crypto.password.PasswordEncoder encoder;
    @Autowired jakarta.persistence.EntityManager entityManager;
    String admin = "starter-test-" + UUID.randomUUID(), reviewer = "reviewer-test-" + UUID.randomUUID(), contributor = "contributor-test-" + UUID.randomUUID();
    String password = UUID.randomUUID().toString();
    @BeforeAll void accounts() {
        provisioner.provision(admin, password, "ADMINISTRATOR"); provisioner.provision(reviewer, password, "ADMINISTRATOR");
        provisioner.provision(contributor, password, "CONTRIBUTOR");
    }
    long count(String table) { return jdbc.queryForObject("SELECT count(*) FROM " + table, Long.class); }
    StarterImportService.Result run() { return command.execute(admin, password); }

    @Test void freshImportCreatesOnlyCuratedRowsWithRealActorsAndRerunsHaveNoEvents() {
        assertEquals(0, count("villages")); assertEquals(0, count("sources"));
        var first = run(); assertFalse(first.alreadyImported());
        assertEquals(2, count("governorates")); assertEquals(10, count("villages")); assertEquals(12, count("sources"));
        assertEquals(15, count("village_sources")); assertEquals(4, count("population_records")); assertEquals(1, count("heritage_items"));
        assertEquals(45, count("audit_logs"));
        assertEquals(4, jdbc.queryForObject("SELECT count(*) FROM population_records WHERE verification_status='PENDING' AND workflow_managed AND reviewed_by IS NULL AND reviewed_at IS NULL", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM villages WHERE latitude IS NOT NULL OR longitude IS NOT NULL OR elevation_m IS NOT NULL OR land_area_km2 IS NOT NULL", Integer.class));
        assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM audit_logs a LEFT JOIN users u ON u.id=a.actor_user_id WHERE u.username IS DISTINCT FROM ? OR a.occurred_at IS NULL", Integer.class, admin));
        var second = run(); assertTrue(second.alreadyImported()); assertEquals(first.ids(), second.ids()); assertEquals(45, count("audit_logs"));
        assertEquals(10, count("villages")); assertEquals(12, count("sources")); assertEquals(4, count("population_records"));
        assertTrue(SecurityContextHolder.getContext().getAuthentication() == null);
    }
    @Test void manualGovernorateIdsAndUnambiguousExistingSourcesVillagesAndCitationsAreReused() {
        jdbc.queryForList("SELECT nextval(pg_get_serial_sequence('governorates','id')) FROM generate_series(1,40)");
        Long bethlehem = jdbc.queryForObject("INSERT INTO governorates(name_ar,name_en) VALUES ('بيت لحم','Bethlehem') RETURNING id", Long.class);
        Long ramallah = jdbc.queryForObject("INSERT INTO governorates(name_ar,name_en) VALUES ('رام الله والبيرة','Ramallah and Al-Bireh') RETURNING id", Long.class);
        var data = loader.load().data(); var source = data.sources().getFirst();
        Long existingSource = jdbc.queryForObject("INSERT INTO sources(title,author_or_organization,url,citation_details) VALUES (?,?,?,'User citation') RETURNING id", Long.class, source.title(), source.organization(), source.url());
        Long existingVillage = jdbc.queryForObject("INSERT INTO villages(name_ar,name_en,governorate_id,location_description) VALUES ('بتير','Battir',?,'User location description') RETURNING id", Long.class, bethlehem);
        Long existingLink = jdbc.queryForObject("INSERT INTO village_sources(village_id,source_id,citation_details) VALUES (?,?,'User association citation') RETURNING id", Long.class, existingVillage, existingSource);
        var imported = run(); assertEquals(bethlehem, imported.ids().get("governorate:bethlehem")); assertEquals(ramallah, imported.ids().get("governorate:ramallah"));
        assertTrue(bethlehem > 40); assertTrue(ramallah > 40);
        assertEquals(existingSource, imported.ids().get("source:battir-location")); assertEquals(existingVillage, imported.ids().get("village:battir")); assertEquals(existingLink, imported.ids().get("link:battir:battir-location"));
        assertEquals(2, count("governorates")); assertEquals(10, count("villages")); assertEquals(12, count("sources"));
        assertEquals("User location description", jdbc.queryForObject("SELECT location_description FROM villages WHERE id=?", String.class, existingVillage));
        assertEquals("User association citation", jdbc.queryForObject("SELECT citation_details FROM village_sources WHERE id=?", String.class, existingLink));
        assertEquals("User citation", jdbc.queryForObject("SELECT citation_details FROM sources WHERE id=?", String.class, existingSource));
        assertFalse(imported.notices().isEmpty());
    }
    @Test void ambiguousGovernoratesStopWithoutSelectingAnId() {
        jdbc.update("INSERT INTO governorates(name_ar,name_en) VALUES ('بيت لحم','Bethlehem'),('محافظة بيت لحم','Bethlehem Governorate')");
        var error = assertThrows(StarterImportException.class, this::run); assertTrue(error.getMessage().contains("Ambiguous"));
        assertEquals(0, count("sources")); assertEquals(0, count("audit_logs"));
    }
    @Test void conflictingVillageAffiliationIsRejected() {
        Long wrong = jdbc.queryForObject("INSERT INTO governorates(name_ar,name_en) VALUES ('رام الله والبيرة','Ramallah and Al-Bireh') RETURNING id", Long.class);
        jdbc.update("INSERT INTO villages(name_ar,name_en,governorate_id) VALUES ('بتير','Battir',?)", wrong);
        assertTrue(assertThrows(StarterImportException.class, this::run).getMessage().contains("Conflicting village governorate"));
    }
    @Test void mixedLanguageIdentityCannotCollapseTwoVillagesIntoOne() {
        Long governorate = jdbc.queryForObject("INSERT INTO governorates(name_ar,name_en) VALUES ('بيت لحم','Bethlehem') RETURNING id", Long.class);
        jdbc.update("INSERT INTO villages(name_ar,name_en,governorate_id) VALUES ('أرطاس','Battir',?)", governorate);
        assertTrue(assertThrows(StarterImportException.class, this::run).getMessage().contains("Ambiguous identity"));
    }
    @Test void malformedReceiptCannotBeIgnoredAndRecreatedAsASecondImport() {
        run(); long events = count("audit_logs");
        // Deliberate corruption fixture, only in the rollback-scoped disposable database.
        jdbc.update("UPDATE audit_logs SET change_summary='{}' WHERE entity_type='STARTER_DATASET'");
        assertTrue(assertThrows(StarterImportException.class, this::run).getMessage().contains("Malformed starter receipt"));
        assertEquals(events, count("audit_logs"));
    }
    @Test void duplicateSourceUrlsAreAmbiguousEvenWithDifferentTitles() {
        var source = loader.load().data().sources().getFirst();
        jdbc.update("INSERT INTO sources(title,url) VALUES ('Manual source one',?),('Manual source two',?)", source.url(), source.url());
        assertTrue(assertThrows(StarterImportException.class, this::run).getMessage().contains("Ambiguous match: source"));
    }
    @Test void aConflictingExistingPopulationValueIsReportedAndNeverReplaced() {
        var data = loader.load().data(); var profile = data.sources().stream().filter(s -> s.key().equals("artas-profile")).findFirst().orElseThrow();
        var claim = data.populations().stream().filter(p -> p.key().equals("artas-2007")).findFirst().orElseThrow();
        Long governorate = jdbc.queryForObject("INSERT INTO governorates(name_ar,name_en) VALUES ('بيت لحم','Bethlehem') RETURNING id", Long.class);
        Long village = jdbc.queryForObject("INSERT INTO villages(name_ar,name_en,governorate_id) VALUES ('أرطاس','Artas',?) RETURNING id", Long.class, governorate);
        Long source = jdbc.queryForObject("INSERT INTO sources(title,author_or_organization,url) VALUES (?,?,?) RETURNING id", Long.class, profile.title(), profile.organization(), profile.url());
        Long actor = jdbc.queryForObject("SELECT id FROM users WHERE username=?", Long.class, admin);
        Long record = jdbc.queryForObject("INSERT INTO population_records(village_id,source_id,population_value,reference_year,comparison_context,verification_status,created_by,workflow_managed) VALUES (?,?,9999,2007,?,'PENDING',?,true) RETURNING id", Long.class, village, source, claim.comparisonContext(), actor);
        assertTrue(assertThrows(StarterImportException.class, this::run).getMessage().contains("Conflicting or legacy population"));
        assertEquals(9999, jdbc.queryForObject("SELECT population_value FROM population_records WHERE id=?", Integer.class, record));
    }
    @Test void receiptHashChangesAndMissingTrackedResourcesStopRatherThanReimporting() throws Exception {
        var first = run(); long village = first.ids().get("village:aboud");
        jdbc.update("UPDATE villages SET name_ar='تعديل المستخدم',name_en='User renamed this',location_description='User edit' WHERE id=?", village);
        jdbc.update("UPDATE sources SET title='User renamed source',citation_details='User changed metadata' WHERE id=?", first.ids().get("source:aboud-profile"));
        long events = count("audit_logs"); assertEquals(first.ids(), run().ids()); assertEquals(events, count("audit_logs"));
        assertEquals("تعديل المستخدم", jdbc.queryForObject("SELECT name_ar FROM villages WHERE id=?", String.class, village));
        assertEquals("User renamed source", jdbc.queryForObject("SELECT title FROM sources WHERE id=?", String.class, first.ids().get("source:aboud-profile")));
        var loaded = loader.load();
        var changed = new StarterDatasetLoader(mapper) {
            @Override public Loaded load() { return new Loaded(loaded.data(), "changed"); }
        };
        assertTrue(assertThrows(StarterImportException.class,
                () -> new StarterImportCommand(users, encoder, changed, service).execute(admin, password)).getMessage().contains("same key"));
        assertThrows(org.springframework.security.authentication.AuthenticationCredentialsNotFoundException.class,
                () -> service.importDataset(new StarterDatasetLoader.Loaded(loaded.data(), "changed")));
        var owner = login(admin);
        mvc.perform(delete("/api/v1/villages/{id}/sources/{source}", village, first.ids().get("source:aboud-profile"))
                .session(owner.cookie()).header(owner.header(), owner.token())).andExpect(status().isNoContent());
        long afterUnlink = count("audit_logs");
        assertTrue(assertThrows(StarterImportException.class, this::run).getMessage().contains("Previously imported resource is missing"));
        assertEquals(afterUnlink, count("audit_logs"));
    }
    @Test void missingWrongDisabledAndInsufficientCredentialsCannotImportOrChangeRoles() {
        assertTrue(assertThrows(StarterImportException.class, () -> command.execute(null, null)).getMessage().contains("QARYATI_STARTER"));
        assertThrows(StarterImportException.class, () -> command.execute(admin, "wrong"));
        assertTrue(assertThrows(StarterImportException.class, () -> command.execute(admin, "a".repeat(73))).getMessage().contains("UTF-8"));
        assertThrows(StarterImportException.class, () -> command.execute(contributor, password));
        jdbc.update("UPDATE users SET enabled=false WHERE username=?", admin);
        entityManager.clear(); // JDBC fixture change must not reuse a stale first-level JPA account.
        assertThrows(StarterImportException.class, this::run);
        assertEquals(0, count("villages")); assertEquals(0, count("audit_logs"));
        assertEquals(1, jdbc.queryForObject("SELECT count(*) FROM user_roles ur JOIN users u ON u.id=ur.user_id WHERE u.username=?", Integer.class, contributor));
    }
    record Session(MockHttpSession cookie, String header, String token) {}
    Session login(String username) throws Exception {
        var initial = mvc.perform(get("/api/v1/auth/csrf")).andExpect(status().isOk()).andReturn();
        var cookie = (MockHttpSession) initial.getRequest().getSession(false); var token = mapper.readTree(initial.getResponse().getContentAsString());
        mvc.perform(post("/api/v1/auth/login").session(cookie).header(token.get("headerName").asString(), token.get("token").asString())
                .contentType(MediaType.APPLICATION_FORM_URLENCODED).param("username", username).param("password", password)).andExpect(status().isOk());
        var refreshed = mvc.perform(get("/api/v1/auth/csrf").session(cookie)).andExpect(status().isOk()).andReturn();
        var csrf = mapper.readTree(refreshed.getResponse().getContentAsString());
        return new Session(cookie, csrf.get("headerName").asString(), csrf.get("token").asString());
    }
    @Test void arabicAndPublicHistorySurviveRealReviewByAnotherAccountWhileRerunsKeepReviewedEdits() throws Exception {
        var imported = run(); long village = imported.ids().get("village:artas"), record = imported.ids().get("population:artas-2007");
        mvc.perform(get("/api/v1/villages/{id}", village)).andExpect(status().isOk()).andExpect(jsonPath("$.nameAr").value("أرطاس"));
        String population = "/api/v1/villages/" + village + "/population-records";
        mvc.perform(get(population)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get(population + "/" + record)).andExpect(status().isNotFound());
        var owner = login(admin);
        mvc.perform(post(population + "/" + record + "/review").session(owner.cookie()).header(owner.header(), owner.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":0,\"decision\":\"APPROVE\"}")).andExpect(status().isForbidden());
        var other = login(reviewer);
        mvc.perform(post(population + "/" + record + "/review").session(other.cookie()).header(other.header(), other.token()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedVersion\":0,\"decision\":\"APPROVE\",\"reason\":\"Checked the cited historical ARIJ page\"}")).andExpect(status().isOk());
        mvc.perform(get(population)).andExpect(status().isOk()).andExpect(jsonPath("$.content[0].populationValue").value(3663)).andExpect(jsonPath("$.content[0].decisionReason").doesNotExist());
        var pending = loader.load().data().populations().stream().filter(p -> p.key().equals("nahhalin-2007")).findFirst().orElseThrow();
        long edited = imported.ids().get("population:nahhalin-2007");
        var updated = Map.of("expectedVersion", 0, "claim", Map.of("sourceId", imported.ids().get("source:nahhalin-profile"), "populationValue", 6830,
                "referenceYear", 2007, "comparisonContext", pending.comparisonContext(), "citationDetails", "User correction pending review"));
        mvc.perform(put("/api/v1/villages/{id}/population-records/{record}", imported.ids().get("village:nahhalin"), edited)
                .session(owner.cookie()).header(owner.header(), owner.token()).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(updated))).andExpect(status().isOk());
        long eventCount = count("audit_logs"); run(); assertEquals(eventCount, count("audit_logs"));
        assertEquals("APPROVED", jdbc.queryForObject("SELECT verification_status FROM population_records WHERE id=?", String.class, record));
        assertEquals(6830, jdbc.queryForObject("SELECT population_value FROM population_records WHERE id=?", Integer.class, edited));
        mvc.perform(get("/api/v1/audit-logs").session(other.cookie()).param("entityType", "STARTER_DATASET")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        long heritage = imported.ids().get("heritage:battir-terraces"), battir = imported.ids().get("village:battir");
        mvc.perform(get("/api/v1/villages/{id}/heritage-items", battir)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(post("/api/v1/villages/{id}/heritage-items/{item}/review", battir, heritage).session(other.cookie()).header(other.header(), other.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"expectedVersion\":0,\"decision\":\"APPROVE\",\"reason\":\"Checked the cited UNESCO description\"}")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/villages/{id}/heritage-items", battir)).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }
    @Test void bundledDataIsOfflineDocumentedAndDisabledByDefault() throws Exception {
        var loaded = loader.load(); assertEquals(10, loaded.data().villages().size()); assertEquals(4, loaded.data().populations().size());
        assertEquals(64, loaded.sha256().length()); assertEquals(0, count("villages"));
        var resource = new org.springframework.core.io.ClassPathResource("starter/palestinian-villages-v1.json");
        try (var input = resource.getInputStream()) {
            String text = new String(input.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            byte[] windows = text.replace("\r\n", "\n").replace("\n", "\r\n").getBytes(java.nio.charset.StandardCharsets.UTF_8);
            assertEquals(loaded.sha256(), loader.parse(windows).sha256());
        }
        assertThrows(StarterImportException.class, () -> StarterDataCommand.requireLocalInvocation(null, "dev", admin, password));
        assertThrows(StarterImportException.class, () -> StarterDataCommand.requireLocalInvocation("true", "prod", admin, password));
        assertThrows(StarterImportException.class, () -> StarterDataCommand.requireLocalInvocation("true", "dev", admin, null));
        assertThrows(StarterImportException.class, () -> StarterDataCommand.requireLocalInvocation("true", "dev", admin, "a".repeat(73)));
        assertDoesNotThrow(() -> StarterDataCommand.requireLocalInvocation("true", "dev", admin, password));
        loaded.data().sources().forEach(s -> { assertNotNull(s.accessedOn()); assertNotNull(s.section()); assertTrue(s.url().startsWith("https://")); });
    }
}
