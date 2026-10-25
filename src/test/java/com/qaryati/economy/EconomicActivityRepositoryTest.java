package com.qaryati.economy;

import com.qaryati.PostgresTestConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@Import(PostgresTestConfiguration.class)
@Transactional
class EconomicActivityRepositoryTest {

    @Autowired
    private EconomicActivityRepository repository;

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

    private EconomicActivity pending(long villageId, long authorId) {
        EconomicActivity activity = new EconomicActivity(
                villageId,
                "Synthetic olive cultivation",
                authorId
        );

        activity.setSourceId(source());
        activity.setActivityType("AGRICULTURE");
        activity.setDescription("Synthetic economic description");

        return repository.saveAndFlush(activity);
    }

    @Test
    void savesPendingActivityAndKeepsItScopedToItsVillage() {
        long villageId = village();
        long otherVillageId = village();
        long authorId = user();

        EconomicActivity saved = pending(villageId, authorId);
        Long id = saved.getId();
        Long sourceId = saved.getSourceId();

        entityManager.clear();

        EconomicActivity found = repository.findByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertEquals(villageId, found.getVillageId().longValue());
        assertEquals(authorId, found.getCreatedBy().longValue());
        assertEquals(sourceId, found.getSourceId());
        assertEquals("Synthetic olive cultivation", found.getName());
        assertEquals("AGRICULTURE", found.getActivityType());
        assertEquals(
                "Synthetic economic description",
                found.getDescription()
        );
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
    void changingActivityIncrementsItsVersion() {
        EconomicActivity activity = pending(village(), user());
        Long id = activity.getId();
        Long villageId = activity.getVillageId();

        entityManager.clear();

        EconomicActivity locked =
                repository.findLockedByIdAndVillageId(
                        id,
                        villageId
                ).orElseThrow();

        assertEquals(0L, locked.getVersion().longValue());

        locked.setDescription("Synthetic corrected description");
        locked.markUpdated();
        repository.saveAndFlush(locked);

        entityManager.clear();

        EconomicActivity updated = repository.findByIdAndVillageId(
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
        EconomicActivity activity = pending(village(), authorId);

        activity.markReviewed(authorId, "APPROVED", null);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(activity)
        );
    }

    @Test
    void databaseRequiresAReasonForRejection() {
        EconomicActivity activity = pending(village(), user());
        long reviewerId = user();

        activity.markReviewed(reviewerId, "REJECTED", "   ");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(activity)
        );
    }

    @Test
    void legacyActivityDoesNotAutomaticallyJoinReviewWorkflow() {
        long villageId = village();

        Long id = jdbc.queryForObject(
                """
                INSERT INTO economic_activities (
                    village_id,
                    name,
                    activity_type,
                    description
                )
                VALUES (?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                villageId,
                "Synthetic legacy activity",
                "AGRICULTURE",
                "Synthetic legacy description"
        );

        EconomicActivity activity =
                repository.findByIdAndVillageId(
                        id,
                        villageId
                ).orElseThrow();

        assertFalse(activity.isWorkflowManaged());
        assertEquals("Synthetic legacy activity", activity.getName());
        assertEquals(0L, activity.getVersion().longValue());
        assertNull(activity.getVerificationStatus());
        assertNull(activity.getCreatedBy());
        assertNull(activity.getSourceId());
        assertNotNull(activity.getCreatedAt());
        assertNotNull(activity.getUpdatedAt());
    }

    @Test
    void savesApprovalByAnotherUser() {
        EconomicActivity activity = pending(village(), user());
        long reviewerId = user();
        Long id = activity.getId();
        Long villageId = activity.getVillageId();

        activity.markReviewed(reviewerId, "APPROVED", null);
        repository.saveAndFlush(activity);

        entityManager.clear();

        EconomicActivity approved =
                repository.findByIdAndVillageId(
                        id,
                        villageId
                ).orElseThrow();

        assertEquals("APPROVED", approved.getVerificationStatus());
        assertEquals(reviewerId, approved.getReviewedBy().longValue());
        assertNotNull(approved.getReviewedAt());
        assertNull(approved.getDecisionReason());
        assertEquals(1L, approved.getVersion().longValue());
    }

    @Test
    void databaseRequiresSourceForManagedActivity() {
        EconomicActivity activity = new EconomicActivity(
                village(),
                "Synthetic activity without source",
                user()
        );

        activity.setActivityType("AGRICULTURE");
        activity.setDescription("Synthetic economic description");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(activity)
        );
    }
}