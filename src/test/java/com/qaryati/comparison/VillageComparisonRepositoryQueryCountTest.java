package com.qaryati.comparison;

import com.qaryati.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.namedparam.SqlParameterSource;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies the exact fixed SQL query count executed by {@link VillageComparisonRepository}
 * against PostgreSQL: 7 queries for 2–4 visible villages (no N+1 growth) and 1 query on
 * early return when no requested village IDs are visible.
 */
@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@Import(PostgresTestConfiguration.class)
@Transactional
class VillageComparisonRepositoryQueryCountTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static class CountingNamedParameterJdbcTemplate extends NamedParameterJdbcTemplate {
        private final AtomicInteger queryCount = new AtomicInteger();

        CountingNamedParameterJdbcTemplate(JdbcTemplate delegate) {
            super(delegate);
        }

        @Override
        public void query(String sql, SqlParameterSource paramSource, RowCallbackHandler rch) {
            queryCount.incrementAndGet();
            super.query(sql, paramSource, rch);
        }

        int getAndResetCount() {
            return queryCount.getAndSet(0);
        }
    }

    private long createVillage(String name) {
        return jdbcTemplate.queryForObject(
                "INSERT INTO villages (name_ar) VALUES (?) RETURNING id",
                Long.class,
                name + "-" + UUID.randomUUID()
        );
    }

    @Test
    void executesExactlySevenQueriesForTwoOrFourVisibleVillagesAndOneWhenNoneVisible() {
        long v1 = createVillage("قرية استعلام 1");
        long v2 = createVillage("قرية استعلام 2");
        long v3 = createVillage("قرية استعلام 3");
        long v4 = createVillage("قرية استعلام 4");

        var countingJdbc = new CountingNamedParameterJdbcTemplate(jdbcTemplate);
        var repository = new VillageComparisonRepository(countingJdbc);

        // 2 visible villages -> exactly 7 fixed bulk queries
        var twoResult = repository.findComparisonDataByIds(List.of(v1, v2));
        assertEquals(2, twoResult.size());
        assertEquals(7, countingJdbc.getAndResetCount());

        // 4 visible villages -> still exactly 7 fixed bulk queries (zero N+1)
        var fourResult = repository.findComparisonDataByIds(List.of(v1, v2, v3, v4));
        assertEquals(4, fourResult.size());
        assertEquals(7, countingJdbc.getAndResetCount());

        // No visible villages -> early return after 1 query
        var emptyResult = repository.findComparisonDataByIds(List.of(Long.MAX_VALUE - 1, Long.MAX_VALUE));
        assertEquals(0, emptyResult.size());
        assertEquals(1, countingJdbc.getAndResetCount());
    }
}
