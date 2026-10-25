package com.qaryati.history;

import com.qaryati.PostgresTestConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@Import(PostgresTestConfiguration.class)
@Transactional
class HistoryEntryRepositoryTest {

    @Autowired
    private HistoryEntryRepository repository;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager entityManager;

    private long village() {
        return jdbc.queryForObject(
                "INSERT INTO villages (name_ar) VALUES (?) RETURNING id",
                Long.class,
                "Synthetic village " + UUID.randomUUID()
        );
    }

    private long source() {
        return jdbc.queryForObject(
                "INSERT INTO sources (title) VALUES (?) RETURNING id",
                Long.class,
                "Synthetic source " + UUID.randomUUID()
        );
    }

    private long user() {
        return jdbc.queryForObject(
                """
                INSERT INTO users (username, enabled)
                VALUES (?, true)
                RETURNING id
                """,
                Long.class,
                "synthetic-" + UUID.randomUUID()
        );
    }

    private HistoryEntry pending(long villageId, long authorId) {
        HistoryEntry entry = new HistoryEntry(
                villageId,
                "Synthetic historical description",
                authorId
        );

        entry.setSourceId(source());
        entry.setEntryType("EVENT");
        entry.setTitle("Synthetic historical event");
        entry.setEventYear(2000);
        entry.setEventDate(LocalDate.of(2000, 1, 1));

        return repository.saveAndFlush(entry);
    }

    @Test
    void savesPendingEntryAndKeepsItScopedToItsVillage() {
        long villageId = village();
        long otherVillageId = village();
        long authorId = user();

        HistoryEntry saved = pending(villageId, authorId);
        Long id = saved.getId();
        Long sourceId = saved.getSourceId();

        entityManager.clear();

        HistoryEntry found = repository.findByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertEquals(villageId, found.getVillageId().longValue());
        assertEquals(authorId, found.getCreatedBy().longValue());
        assertEquals(sourceId, found.getSourceId());
        assertEquals("EVENT", found.getEntryType());
        assertEquals("Synthetic historical event", found.getTitle());
        assertEquals(
                "Synthetic historical description",
                found.getDescription()
        );
        assertEquals(2000, found.getEventYear().intValue());
        assertEquals(LocalDate.of(2000, 1, 1), found.getEventDate());
        assertEquals("PENDING", found.getVerificationStatus());
        assertTrue(found.isWorkflowManaged());
        assertEquals(0L, found.getVersion().longValue());
        assertNotNull(found.getCreatedAt());
        assertNotNull(found.getUpdatedAt());
        assertNull(found.getReviewedBy());
        assertNull(found.getReviewedAt());
        assertNull(found.getDecisionReason());

        assertTrue(
                repository.findByIdAndVillageId(
                        id,
                        otherVillageId
                ).isEmpty()
        );
    }

    @Test
    void changingEntryIncrementsItsVersion() {
        HistoryEntry entry = pending(village(), user());
        Long id = entry.getId();
        Long villageId = entry.getVillageId();

        entityManager.clear();

        HistoryEntry locked = repository.findLockedByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertEquals(0L, locked.getVersion().longValue());

        locked.setDescription("Synthetic corrected description");
        locked.markUpdated();
        repository.saveAndFlush(locked);

        entityManager.clear();

        HistoryEntry updated = repository.findByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertEquals(1L, updated.getVersion().longValue());
        assertEquals(
                "Synthetic corrected description",
                updated.getDescription()
        );
    }

    @Test
    void databaseRejectsSelfReview() {
        long authorId = user();
        HistoryEntry entry = pending(village(), authorId);

        entry.markReviewed(authorId, "APPROVED", null);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(entry)
        );
    }

    @Test
    void databaseRequiresAReasonForRejection() {
        HistoryEntry entry = pending(village(), user());
        long reviewerId = user();

        entry.markReviewed(reviewerId, "REJECTED", "   ");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(entry)
        );
    }

    @Test
    void legacyEntryDoesNotAutomaticallyJoinReviewWorkflow() {
        long villageId = village();

        Long id = jdbc.queryForObject(
                """
                INSERT INTO history_entries (
                    village_id,
                    description,
                    verification_status
                )
                VALUES (?, ?, ?)
                RETURNING id
                """,
                Long.class,
                villageId,
                "Synthetic legacy description",
                "APPROVED"
        );

        HistoryEntry entry = repository.findByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertFalse(entry.isWorkflowManaged());
        assertEquals("APPROVED", entry.getVerificationStatus());
        assertEquals(0L, entry.getVersion().longValue());
        assertNull(entry.getCreatedBy());
        assertNull(entry.getSourceId());
    }
}