package com.qaryati.heritage;

import com.qaryati.PostgresTestConfiguration;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@Import(PostgresTestConfiguration.class)
@Transactional
class HeritageItemRepositoryTest {

    @Autowired
    private HeritageItemRepository repository;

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

    private HeritageItem pending(long villageId, long authorId) {
        HeritageItem item = new HeritageItem(
                villageId,
                "Synthetic heritage site",
                authorId
        );

        item.setSourceId(source());
        item.setItemType("LANDMARK");
        item.setDescription("Synthetic heritage description");
        item.setLatitude(new BigDecimal("32.22"));
        item.setLongitude(new BigDecimal("35.26"));

        return repository.saveAndFlush(item);
    }

    @Test
    void savesPendingItemAndKeepsItScopedToItsVillage() {
        long villageId = village();
        long otherVillageId = village();
        long authorId = user();

        HeritageItem saved = pending(villageId, authorId);
        Long id = saved.getId();
        Long sourceId = saved.getSourceId();

        entityManager.clear();

        HeritageItem found = repository.findByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertEquals(villageId, found.getVillageId().longValue());
        assertEquals(authorId, found.getCreatedBy().longValue());
        assertEquals(sourceId, found.getSourceId());
        assertEquals("Synthetic heritage site", found.getName());
        assertEquals("LANDMARK", found.getItemType());
        assertEquals(
                "Synthetic heritage description",
                found.getDescription()
        );
        assertEquals(
                0,
                new BigDecimal("32.22").compareTo(found.getLatitude())
        );
        assertEquals(
                0,
                new BigDecimal("35.26").compareTo(found.getLongitude())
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
    void changingItemIncrementsItsVersion() {
        HeritageItem item = pending(village(), user());
        Long id = item.getId();
        Long villageId = item.getVillageId();

        entityManager.clear();

        HeritageItem locked = repository.findLockedByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertEquals(0L, locked.getVersion().longValue());

        locked.setDescription("Synthetic corrected description");
        locked.markUpdated();
        repository.saveAndFlush(locked);

        entityManager.clear();

        HeritageItem updated = repository.findByIdAndVillageId(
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
        HeritageItem item = pending(village(), authorId);

        item.markReviewed(authorId, "APPROVED", null);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(item)
        );
    }

    @Test
    void databaseRequiresAReasonForRejection() {
        HeritageItem item = pending(village(), user());
        long reviewerId = user();

        item.markReviewed(reviewerId, "REJECTED", "   ");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(item)
        );
    }

    @Test
    void legacyItemDoesNotAutomaticallyJoinReviewWorkflow() {
        long villageId = village();

        Long id = jdbc.queryForObject(
                """
                INSERT INTO heritage_items (
                    village_id,
                    name,
                    verification_status
                )
                VALUES (?, ?, ?)
                RETURNING id
                """,
                Long.class,
                villageId,
                "Synthetic legacy heritage",
                "APPROVED"
        );

        HeritageItem item = repository.findByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertFalse(item.isWorkflowManaged());
        assertEquals("APPROVED", item.getVerificationStatus());
        assertEquals(0L, item.getVersion().longValue());
        assertNull(item.getCreatedBy());
        assertNull(item.getSourceId());
    }

    @Test
    void databaseRejectsLatitudeOutsideAllowedRange() {
        HeritageItem item = pending(village(), user());

        item.setLatitude(new BigDecimal("91"));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(item)
        );
    }

    @Test
    void savesApprovalByAnotherUser() {
        HeritageItem item = pending(village(), user());
        long reviewerId = user();
        Long id = item.getId();
        Long villageId = item.getVillageId();

        item.markReviewed(reviewerId, "APPROVED", null);
        repository.saveAndFlush(item);

        entityManager.clear();

        HeritageItem approved = repository.findByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertEquals("APPROVED", approved.getVerificationStatus());
        assertEquals(reviewerId, approved.getReviewedBy().longValue());
        assertNotNull(approved.getReviewedAt());
        assertNull(approved.getDecisionReason());
        assertEquals(1L, approved.getVersion().longValue());
    }
}