package com.qaryati.seed;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Seeding on disposable PostgreSQL; the runner bean itself must not exist outside dev. */
@SpringBootTest
@Import(com.qaryati.PostgresTestConfiguration.class)
class DevSeedDataRunnerTest {
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transactions;
    @Autowired ApplicationContext context;

    int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    @Test
    void runnerIsNotRegisteredInTheTestProfile() {
        assertTrue(context.getBeansOfType(DevSeedDataRunner.class).isEmpty());
    }

    @Test
    void seedsSyntheticDataIdempotentlyAndTopsUp() {
        DevSeedDataRunner small = new DevSeedDataRunner(jdbc, transactions, 30);
        transactions.executeWithoutResult(status -> small.seed());
        transactions.executeWithoutResult(status -> small.seed());

        assertEquals(30, count("SELECT count(*) FROM villages WHERE name_en LIKE 'SEED-Village-%'"));
        assertEquals(DevSeedDataRunner.GOVERNORATES, count("SELECT count(*) FROM governorates WHERE name_en LIKE 'SEED-Governorate-%'"));
        assertEquals(10, count("SELECT count(*) FROM village_names WHERE name LIKE 'SEED-Alt-%'"));
        assertEquals(1, count("SELECT count(*) FROM sources WHERE title = 'SEED-Source load testing'"));
        assertEquals(0, count("""
                SELECT count(*) FROM villages WHERE name_en LIKE 'SEED-Village-%'
                AND (latitude NOT BETWEEN 29.4 AND 33.4 OR longitude NOT BETWEEN 34.2 AND 35.95 OR land_area_km2 <= 0)"""));

        transactions.executeWithoutResult(status -> new DevSeedDataRunner(jdbc, transactions, 45).seed());
        assertEquals(45, count("SELECT count(*) FROM villages WHERE name_en LIKE 'SEED-Village-%'"));
        assertEquals(15, count("SELECT count(*) FROM village_names WHERE name LIKE 'SEED-Alt-%'"));
        assertEquals(45, count("SELECT count(DISTINCT name_en) FROM villages WHERE name_en LIKE 'SEED-Village-%'"));
    }
}
