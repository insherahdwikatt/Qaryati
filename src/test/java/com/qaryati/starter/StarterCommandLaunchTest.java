package com.qaryati.starter;

import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.testcontainers.junit.jupiter.*;
import org.testcontainers.postgresql.PostgreSQLContainer;
import static org.junit.jupiter.api.Assertions.*;

/** Launch the actual one-shot main in a child JVM, pointed only at this disposable DB. */
@Testcontainers
class StarterCommandLaunchTest {
    @Container static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
    @Test void actualCommandImportsThenExitsAndRerunsWithoutSyntheticOrProvisioningSideEffects() throws Exception {
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()).load().migrate();
        String username = "command-test-" + UUID.randomUUID(), password = UUID.randomUUID().toString();
        try (var connection = connection()) {
            long role;
            try (var statement = connection.createStatement(); var rows = statement.executeQuery("INSERT INTO roles(name) VALUES ('ADMINISTRATOR') RETURNING id")) { assertTrue(rows.next()); role = rows.getLong(1); }
            long user;
            try (var statement = connection.prepareStatement("INSERT INTO users(username,password_hash,enabled) VALUES (?,?,true) RETURNING id")) {
                statement.setString(1, username); statement.setString(2, new BCryptPasswordEncoder(12).encode(password));
                try (var rows = statement.executeQuery()) { assertTrue(rows.next()); user = rows.getLong(1); }
            }
            try (var statement = connection.prepareStatement("INSERT INTO user_roles(user_id,role_id) VALUES (?,?)")) { statement.setLong(1,user); statement.setLong(2,role); statement.executeUpdate(); }
        }
        String first = launch(username, password); assertTrue(first.contains("Starter dataset imported atomically"));
        String second = launch(username, password); assertTrue(second.contains("Starter dataset already imported"));
        try (var connection = connection(); var statement = connection.createStatement()) {
            for (var entry : Map.of("users",1,"governorates",2,"villages",10,"sources",12,"village_sources",15,"population_records",4,"heritage_items",1,"audit_logs",45).entrySet()) {
                try (var rows = statement.executeQuery("SELECT count(*) FROM " + entry.getKey())) { assertTrue(rows.next()); assertEquals(entry.getValue(), rows.getInt(1), entry.getKey()); }
            }
        }
    }
    Connection connection() throws SQLException { return DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword()); }
    String launch(String username, String password) throws Exception {
        Path arguments = Files.createTempFile(Path.of("target"), "starter-command-", ".args");
        Path log = Files.createTempFile(Path.of("target"), "starter-command-", ".log");
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")).replace('\\','/');
        Files.writeString(arguments, "-cp\n\"" + classpath + "\"\ncom.qaryati.starter.StarterDataCommand\n");
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        String packaged = System.getProperty("starter.jar");
        ProcessBuilder builder;
        if (packaged == null) builder = new ProcessBuilder(java, "@" + arguments.toAbsolutePath());
        else {
            Path jar = Path.of(packaged).toAbsolutePath(); assertTrue(Files.isRegularFile(jar), "Build the executable jar first");
            // This is exactly compose.starter.yaml's launcher, without starting the development app.
            builder = new ProcessBuilder(java, "-Dloader.main=com.qaryati.starter.StarterDataCommand", "-cp", jar.toString(),
                    "org.springframework.boot.loader.launch.PropertiesLauncher");
        }
        var env = builder.environment(); env.put("SPRING_PROFILES_ACTIVE","dev"); env.put("QARYATI_STARTER_ENABLED","true");
        env.put("SPRING_DATASOURCE_URL",postgres.getJdbcUrl()); env.put("SPRING_DATASOURCE_USERNAME",postgres.getUsername()); env.put("QARYATI_DB_PASSWORD",postgres.getPassword());
        env.put("QARYATI_STARTER_USERNAME",username); env.put("QARYATI_STARTER_PASSWORD",password);
        // The dedicated entry point MUST override unrelated startup flags, not run either provisioner/seed.
        env.put("QARYATI_SEED_ENABLED","true"); env.put("QARYATI_PROVISION_ENABLED","true");
        env.put("QARYATI_PROVISION_USERNAME","must-not-be-created"); env.put("QARYATI_PROVISION_PASSWORD",UUID.randomUUID().toString()); env.put("QARYATI_PROVISION_ROLE","ADMINISTRATOR");
        builder.redirectErrorStream(true).redirectOutput(log.toFile());
        var process = builder.start();
        try { assertTrue(process.waitFor(90, TimeUnit.SECONDS), "One-shot command timed out; inspect ignored target log"); assertEquals(0,process.exitValue(), "Command failed; inspect ignored " + log); }
        finally { if(process.isAlive()) process.destroyForcibly(); }
        return Files.readString(log);
    }
}
