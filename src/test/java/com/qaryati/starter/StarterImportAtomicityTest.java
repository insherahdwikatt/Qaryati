package com.qaryati.starter;

import com.qaryati.user.AccountProvisioner;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;

/** No wrapping test transaction: prove the import's own commit/rollback boundary. */
@SpringBootTest
@Testcontainers
class StarterImportAtomicityTest {
    @Container @ServiceConnection static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
    @Autowired StarterImportCommand command;
    @Autowired AccountProvisioner provisioner;
    @Autowired JdbcTemplate jdbc;
    @Test void lateDeferredReceiptFailureRollsBackAllRowsAndEventsAndRetryIsSafe() throws Exception {
        String username = "atomic-test-" + UUID.randomUUID(), password = UUID.randomUUID().toString();
        provisioner.provision(username, password, "ADMINISTRATOR");
        jdbc.execute("CREATE FUNCTION starter_reject_receipt() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.entity_type='STARTER_DATASET' THEN RAISE EXCEPTION 'synthetic receipt failure'; END IF; RETURN NEW; END $$");
        jdbc.execute("CREATE CONSTRAINT TRIGGER starter_reject_receipt AFTER INSERT ON audit_logs DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION starter_reject_receipt()");
        try { assertThrows(RuntimeException.class, () -> command.execute(username, password)); }
        finally { jdbc.execute("DROP TRIGGER starter_reject_receipt ON audit_logs"); jdbc.execute("DROP FUNCTION starter_reject_receipt()"); }
        for (String table : new String[]{"governorates", "sources", "villages", "village_sources", "population_records", "heritage_items", "audit_logs"})
            assertEquals(0, jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class), table);
        try (var executor = java.util.concurrent.Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> command.execute(username, password).alreadyImported());
            var second = executor.submit(() -> command.execute(username, password).alreadyImported());
            var outcomes = new java.util.HashSet<>(java.util.List.of(first.get(30, java.util.concurrent.TimeUnit.SECONDS), second.get(30, java.util.concurrent.TimeUnit.SECONDS)));
            assertEquals(java.util.Set.of(false,true), outcomes); // one import, one preserved receipt
        }
        assertTrue(command.execute(username, password).alreadyImported());
        assertEquals(45, jdbc.queryForObject("SELECT count(*) FROM audit_logs", Integer.class));
    }
}
