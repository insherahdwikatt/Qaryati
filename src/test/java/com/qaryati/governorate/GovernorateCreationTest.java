package com.qaryati.governorate;

import com.qaryati.user.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.ObjectMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"QARYATI_PROVISION_ENABLED=false", "spring.cache.type=caffeine"})
@AutoConfigureMockMvc
@Testcontainers
class GovernorateCreationTest {
    @Container @ServiceConnection static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired GovernorateRepository repository;
    @Autowired RoleRepository roles;
    @Autowired UserAccountRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    record Client(MockHttpSession session, String header, String token) {}
    Client csrf(MockHttpSession session) throws Exception {
        var req=get("/api/v1/auth/csrf"); if(session!=null) req.session(session);
        var result=mvc.perform(req).andExpect(status().isOk()).andReturn();
        var json=mapper.readTree(result.getResponse().getContentAsString());
        return new Client((MockHttpSession)result.getRequest().getSession(false),json.get("headerName").asString(),json.get("token").asString());
    }
    Client login(String... grants) throws Exception {
        Set<Role> persisted=new HashSet<>();
        for(String role:grants) persisted.add(roles.findByName(role).orElseGet(()->roles.saveAndFlush(new Role(role))));
        String name="gov-test-"+UUID.randomUUID(), password=UUID.randomUUID().toString();
        users.saveAndFlush(new UserAccount(name,encoder.encode(password),true,persisted));
        var client=csrf(null);
        mvc.perform(with(client,post("/api/v1/auth/login")).contentType(MediaType.APPLICATION_FORM_URLENCODED)
            .param("username",name).param("password",password)).andExpect(status().isOk());
        return csrf(client.session());
    }
    MockHttpServletRequestBuilder with(Client c,MockHttpServletRequestBuilder req){return req.session(c.session()).header(c.header(),c.token());}
    String body(String ar,String en){return mapper.writeValueAsString(Map.of("nameAr",ar,"nameEn",en));}
    MvcResult create(Client c,String body) throws Exception {return mvc.perform(with(c,post("/api/v1/governorates")).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();}
    long audits(){return jdbc.queryForObject("SELECT count(*) FROM audit_logs WHERE entity_type='GOVERNORATE'",Long.class);}

    @Test void createsAuditedGovernorateEvictsPublicCacheAndRerunDoesNotWrite() throws Exception {
        var admin=login("ADMINISTRATOR"); String tag=UUID.randomUUID().toString();
        mvc.perform(get("/api/v1/governorates")).andExpect(status().isOk());
        long before=audits();var created=create(admin,body("نابلس "+tag,"Nablus "+tag));
        assertEquals(201,created.getResponse().getStatus());
        long id=mapper.readTree(created.getResponse().getContentAsString()).get("id").asLong();
        assertEquals(before+1,audits());
        assertTrue(mvc.perform(get("/api/v1/governorates")).andReturn().getResponse().getContentAsString().contains(tag));
        var repeated=create(admin,body("  نابلس "+tag+"  ","NABLUS "+tag));
        assertEquals(200,repeated.getResponse().getStatus());
        assertEquals(id,mapper.readTree(repeated.getResponse().getContentAsString()).get("id").asLong());
        assertEquals(before+1,audits());
    }
    @Test void permissionsAndCsrfDoNotPermitWritesByOtherRoles() throws Exception {
        long before=repository.count(), audit=audits();
        assertEquals(401,create(csrf(null),body("اختبار","Test")).getResponse().getStatus());
        for(String role:new String[]{"CONTRIBUTOR","VERIFIER",""}) {
            var client=role.isEmpty()?login():login(role);
            assertEquals(403,create(client,body("اختبار","Test")).getResponse().getStatus());
        }
        var admin=login("ADMINISTRATOR");
        mvc.perform(post("/api/v1/governorates").session(admin.session()).contentType(MediaType.APPLICATION_JSON)
            .content(body("اختبار","Test"))).andExpect(status().isForbidden());
        assertEquals(before,repository.count()); assertEquals(audit,audits());
    }
    @Test void invalidAndUnknownFieldsFailBeforePersistence() throws Exception {
        var admin=login("ADMINISTRATOR");long before=repository.count();
        assertEquals(400,create(admin,"{\"nameAr\":\" \"}").getResponse().getStatus());
        assertEquals(400,create(admin,"{\"nameAr\":\"اختبار\",\"id\":123}").getResponse().getStatus());
        assertEquals(before,repository.count());
    }
    @Test void conflictingNamesAndAmbiguousLegacyRowsStopWithoutChangingThem() throws Exception {
        var admin=login("ADMINISTRATOR");String tag=UUID.randomUUID().toString();
        repository.saveAndFlush(new Governorate("نابلس "+tag,"Nablus "+tag));
        long before=repository.count(), audit=audits();
        assertEquals(409,create(admin,body("نابلس "+tag,"Different "+tag)).getResponse().getStatus());
        repository.saveAndFlush(new Governorate("نابلس "+tag,"Nablus "+tag));
        assertEquals(409,create(admin,body("نابلس "+tag,"Nablus "+tag)).getResponse().getStatus());
        assertEquals(before+1,repository.count());assertEquals(audit,audits());
    }
    @Test void concurrentCreatesReuseOneIdentityAndRecordOneAudit() throws Exception {
        var admin=login("ADMINISTRATOR");String tag=UUID.randomUUID().toString();String body=body("نابلس "+tag,"Nablus "+tag);
        long before=repository.count(), audit=audits();
        try(var executor=Executors.newFixedThreadPool(2)) {
            var gate=new CountDownLatch(1);
            Callable<Integer> task=()->{gate.await();return create(admin,body).getResponse().getStatus();};
            var a=executor.submit(task);var b=executor.submit(task);gate.countDown();
            assertEquals(Set.of(200,201),Set.of(a.get(15,TimeUnit.SECONDS),b.get(15,TimeUnit.SECONDS)));
        }
        assertEquals(before+1,repository.count());assertEquals(audit+1,audits());
    }
    @Test void auditFailureRollsBackGovernorateCreation() throws Exception {
        var admin=login("ADMINISTRATOR");long before=repository.count(), audit=audits();
        jdbc.execute("CREATE FUNCTION fail_governorate_audit() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.entity_type='GOVERNORATE' THEN RAISE EXCEPTION 'isolated audit failure'; END IF; RETURN NEW; END $$");
        jdbc.execute("CREATE TRIGGER fail_governorate_audit BEFORE INSERT ON audit_logs FOR EACH ROW EXECUTE FUNCTION fail_governorate_audit()");
        try {
            String tag=UUID.randomUUID().toString();assertEquals(500,create(admin,body("اختبار "+tag,"Test "+tag)).getResponse().getStatus());
            assertEquals(before,repository.count());assertEquals(audit,audits());
        } finally {
            jdbc.execute("DROP TRIGGER fail_governorate_audit ON audit_logs");jdbc.execute("DROP FUNCTION fail_governorate_audit()");
        }
    }
}
