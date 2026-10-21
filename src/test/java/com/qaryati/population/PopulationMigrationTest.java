package com.qaryati.population;

import java.sql.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;

@Testcontainers
class PopulationMigrationTest {
    @Container static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
    @Test void forwardMigrationPreservesDuplicateLegacyEvidenceWithoutInventingActorsOrApproval() throws Exception {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .target("2").load().migrate();
        try (Connection connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                Statement statement = connection.createStatement()) {
            statement.execute("INSERT INTO villages(id,name_ar) VALUES (8001,'Synthetic migration village')");
            statement.execute("INSERT INTO sources(id,title) VALUES (8001,'Synthetic migration source')");
            statement.execute("INSERT INTO population_records(id,village_id,source_id,population_value,reference_date,notes,verification_status) VALUES "
                    + "(8001,8001,8001,100,'1900-01-02','Original methodology','APPROVED'),(8002,8001,8001,101,'1900-01-02','Competing legacy evidence',NULL)");
        }
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()).load().migrate();
        try (Connection connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
                Statement statement = connection.createStatement();
                ResultSet rows = statement.executeQuery("SELECT * FROM population_records ORDER BY id")) {
            assertTrue(rows.next()); assertEquals(8001, rows.getLong("id")); assertEquals(100, rows.getLong("population_value"));
            assertEquals("1900-01-02", rows.getString("reference_date")); assertNull(rows.getObject("reference_year"));
            assertEquals("Original methodology", rows.getString("notes")); assertEquals("APPROVED", rows.getString("legacy_verification_status"));
            assertEquals("LEGACY_UNREVIEWED", rows.getString("verification_status")); assertFalse(rows.getBoolean("workflow_managed"));
            assertNull(rows.getObject("created_by")); assertNull(rows.getObject("reviewed_by"));
            assertEquals(0, rows.getLong("version")); assertTrue(rows.next()); assertEquals(101, rows.getLong("population_value"));
            assertNull(rows.getString("legacy_verification_status")); assertEquals("LEGACY_UNREVIEWED", rows.getString("verification_status"));
            assertFalse(rows.next());
        }
    }
}
