package com.qaryati.facility;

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
class FacilityRepositoryTest {

    @Autowired
    private FacilityRepository repository;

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

    private Facility pending(long villageId, long authorId) {
        Facility facility = new Facility(
                villageId,
                "Synthetic school",
                authorId
        );

        facility.setSourceId(source());
        facility.setFacilityType("SCHOOL");
        facility.setDescription("Synthetic facility description");
        facility.setLatitude(new BigDecimal("32.22"));
        facility.setLongitude(new BigDecimal("35.26"));

        return repository.saveAndFlush(facility);
    }

    @Test
    void savesPendingFacilityAndKeepsItScopedToItsVillage() {
        long villageId = village();
        long otherVillageId = village();
        long authorId = user();

        Facility saved = pending(villageId, authorId);
        Long id = saved.getId();
        Long sourceId = saved.getSourceId();

        entityManager.clear();

        Facility found = repository.findByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertEquals(villageId, found.getVillageId().longValue());
        assertEquals(authorId, found.getCreatedBy().longValue());
        assertEquals(sourceId, found.getSourceId());
        assertEquals("Synthetic school", found.getName());
        assertEquals("SCHOOL", found.getFacilityType());
        assertEquals(
                "Synthetic facility description",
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
    void changingFacilityIncrementsItsVersion() {
        Facility facility = pending(village(), user());
        Long id = facility.getId();
        Long villageId = facility.getVillageId();

        entityManager.clear();

        Facility locked = repository.findLockedByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertEquals(0L, locked.getVersion().longValue());

        locked.setDescription("Synthetic corrected description");
        locked.markUpdated();
        repository.saveAndFlush(locked);

        entityManager.clear();

        Facility updated = repository.findByIdAndVillageId(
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
        Facility facility = pending(village(), authorId);

        facility.markReviewed(authorId, "APPROVED", null);

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(facility)
        );
    }

    @Test
    void databaseRequiresAReasonForRejection() {
        Facility facility = pending(village(), user());
        long reviewerId = user();

        facility.markReviewed(reviewerId, "REJECTED", "   ");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(facility)
        );
    }

    @Test
    void legacyFacilityDoesNotAutomaticallyJoinReviewWorkflow() {
        long villageId = village();

        Long id = jdbc.queryForObject(
                """
                INSERT INTO facilities (
                    village_id,
                    name,
                    facility_type,
                    description
                )
                VALUES (?, ?, ?, ?)
                RETURNING id
                """,
                Long.class,
                villageId,
                "Synthetic legacy facility",
                "SCHOOL",
                "Synthetic legacy description"
        );

        Facility facility = repository.findByIdAndVillageId(
                id,
                villageId
        ).orElseThrow();

        assertFalse(facility.isWorkflowManaged());
        assertEquals("Synthetic legacy facility", facility.getName());
        assertEquals(0L, facility.getVersion().longValue());
        assertNull(facility.getVerificationStatus());
        assertNull(facility.getCreatedBy());
        assertNull(facility.getSourceId());
        assertNotNull(facility.getCreatedAt());
        assertNotNull(facility.getUpdatedAt());
    }

    @Test
    void databaseRejectsLatitudeOutsideAllowedRange() {
        Facility facility = pending(village(), user());

        facility.setLatitude(new BigDecimal("91"));

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(facility)
        );
    }

    @Test
    void savesApprovalByAnotherUser() {
        Facility facility = pending(village(), user());
        long reviewerId = user();
        Long id = facility.getId();
        Long villageId = facility.getVillageId();

        facility.markReviewed(reviewerId, "APPROVED", null);
        repository.saveAndFlush(facility);

        entityManager.clear();

        Facility approved = repository.findByIdAndVillageId(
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
    void databaseRequiresSourceForManagedFacility() {
        Facility facility = new Facility(
                village(),
                "Synthetic facility without source",
                user()
        );

        facility.setFacilityType("SCHOOL");
        facility.setDescription("Synthetic facility description");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> repository.saveAndFlush(facility)
        );
    }
}