package com.qaryati.seed;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Inserts clearly synthetic load-testing data. Active only with the {@code dev} profile AND
 * {@code qaryati.seed.enabled=true} (QARYATI_SEED_ENABLED), so it never runs in test or prod and
 * never surprises an existing development database. Idempotent: every row is tagged with the
 * {@code SEED-} prefix and the runner only tops up missing villages.
 *
 * <p>Seed rows bypass the API and its audit trail on purpose; they are fixtures, not evidence.
 * Remove them with the SQL in docs/performance.md if needed.
 */
@Component
@Profile("dev")
@ConditionalOnProperty(name = "qaryati.seed.enabled", havingValue = "true")
public class DevSeedDataRunner implements ApplicationRunner {
    static final String PREFIX = "SEED-";
    static final int GOVERNORATES = 16;
    private static final Logger log = LoggerFactory.getLogger(DevSeedDataRunner.class);

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final int villageCount;

    public DevSeedDataRunner(JdbcTemplate jdbc, TransactionTemplate transactions,
            @org.springframework.beans.factory.annotation.Value("${qaryati.seed.village-count:2000}") int villageCount) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.villageCount = villageCount;
    }

    @Override
    public void run(ApplicationArguments args) {
        transactions.executeWithoutResult(status -> seed());
    }

    void seed() {
        List<Long> governorates = governorates();
        sourceId();
        Integer existing = jdbc.queryForObject("SELECT count(*) FROM villages WHERE name_en LIKE 'SEED-Village-%'", Integer.class);
        int start = existing == null ? 0 : existing;
        if (start >= villageCount) {
            log.info("Seed data already present ({} synthetic villages); nothing to do.", start);
            return;
        }
        Random random = new Random(42L + start);
        List<Object[]> villages = new ArrayList<>();
        for (int i = start + 1; i <= villageCount; i++) {
            String number = String.format("%04d", i);
            villages.add(new Object[] {
                    governorates.get(i % governorates.size()),
                    "قرية تجريبية " + number,
                    PREFIX + "Village-" + number,
                    "Synthetic load-test record; not real village data.",
                    decimal(29.5 + random.nextDouble() * 3.8, 6),
                    decimal(34.3 + random.nextDouble() * 1.6, 6),
                    decimal(-300 + random.nextDouble() * 1300, 1),
                    decimal(0.5 + random.nextDouble() * 40, 2)});
        }
        jdbc.batchUpdate("""
                INSERT INTO villages (governorate_id, name_ar, name_en, location_description, latitude, longitude,
                                      elevation_m, land_area_km2)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)""", villages);
        // Every third new village gets an alternative name, exercising the native name search.
        jdbc.update("""
                INSERT INTO village_names (village_id, name, language_code, name_type, notes)
                SELECT v.id, 'SEED-Alt-' || substring(v.name_en FROM 14), 'en', 'alternative', 'Synthetic'
                FROM villages v
                WHERE v.name_en LIKE 'SEED-Village-%'
                  AND CAST(substring(v.name_en FROM 14) AS INTEGER) > ?
                  AND CAST(substring(v.name_en FROM 14) AS INTEGER) % 3 = 0
                ON CONFLICT DO NOTHING""", start);
        log.info("Seeded {} synthetic villages (total {}).", villageCount - start, villageCount);
    }

    private List<Long> governorates() {
        for (int i = 1; i <= GOVERNORATES; i++) {
            String english = PREFIX + "Governorate-" + String.format("%02d", i);
            Integer present = jdbc.queryForObject("SELECT count(*) FROM governorates WHERE name_en = ?", Integer.class, english);
            if (present == null || present == 0) {
                jdbc.update("INSERT INTO governorates (name_ar, name_en) VALUES (?, ?)",
                        "محافظة تجريبية " + String.format("%02d", i), english);
            }
        }
        return jdbc.queryForList("SELECT id FROM governorates WHERE name_en LIKE 'SEED-Governorate-%' ORDER BY id", Long.class);
    }

    /** One synthetic source so the k6 write scenario can cite it via /api/v1/source-references. */
    private void sourceId() {
        Integer present = jdbc.queryForObject("SELECT count(*) FROM sources WHERE title = 'SEED-Source load testing'", Integer.class);
        if (present == null || present == 0) {
            jdbc.update("""
                    INSERT INTO sources (title, source_type, author_or_organization, citation_details)
                    VALUES ('SEED-Source load testing', 'other', 'Qaryati team', 'Synthetic; not a real source')""");
        }
    }

    private static BigDecimal decimal(double value, int scale) {
        return BigDecimal.valueOf(value).setScale(scale, RoundingMode.HALF_UP);
    }
}
