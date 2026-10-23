package com.qaryati.village;

import com.qaryati.PostgresTestConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@Import(PostgresTestConfiguration.class)
@Transactional
class VillageNeighborRepositoryTest {

    @Autowired
    private VillageRepository villages;

    @Autowired
    private VillageNeighborRepository neighbors;

    private Village village(String name) {
        return villages.saveAndFlush(new Village(name));
    }

    @Test
    void savesRelationshipAndItsDescription() {
        Village first = village("Synthetic first village");
        Village second = village("Synthetic second village");

        VillageNeighbor saved = neighbors.saveAndFlush(
                new VillageNeighbor(first, second, "Synthetic east neighbor")
        );

        VillageNeighbor found = neighbors
                .findByVillageIdAndNeighborVillageId(
                        first.getId(),
                        second.getId()
                )
                .orElseThrow();

        assertNotNull(saved.getId());
        assertEquals(saved.getId(), found.getId());
        assertEquals(first.getId(), found.getVillage().getId());
        assertEquals(second.getId(), found.getNeighborVillage().getId());
        assertEquals(
                "Synthetic east neighbor",
                found.getRelationshipDescription()
        );
    }

    @Test
    void listsOnlyRequestedVillageNeighborsInOrder() {
        Village first = village("Synthetic first village");
        Village second = village("Synthetic second village");
        Village third = village("Synthetic third village");

        neighbors.saveAndFlush(
                new VillageNeighbor(first, third, null)
        );

        neighbors.saveAndFlush(
                new VillageNeighbor(first, second, null)
        );

        neighbors.saveAndFlush(
                new VillageNeighbor(second, third, null)
        );

        List<VillageNeighbor> result = neighbors
                .findByVillageIdOrderByNeighborVillageIdAsc(first.getId());

        assertEquals(
                List.of(second.getId(), third.getId()),
                result.stream()
                        .map(link -> link.getNeighborVillage().getId())
                        .toList()
        );
    }

    @Test
    void doesNotAutomaticallyCreateReverseRelationship() {
        Village first = village("Synthetic first village");
        Village second = village("Synthetic second village");

        neighbors.saveAndFlush(
                new VillageNeighbor(first, second, null)
        );

        assertTrue(
                neighbors.findByVillageIdAndNeighborVillageId(
                        second.getId(),
                        first.getId()
                ).isEmpty()
        );
    }

    @Test
    void databaseRejectsSelfRelationship() {
        Village village = village("Synthetic village");

        assertThrows(
                DataIntegrityViolationException.class,
                () -> neighbors.saveAndFlush(
                        new VillageNeighbor(village, village, null)
                )
        );
    }

    @Test
    void databaseRejectsDuplicateDirectedRelationship() {
        Village first = village("Synthetic first village");
        Village second = village("Synthetic second village");

        neighbors.saveAndFlush(
                new VillageNeighbor(first, second, "Original description")
        );

        assertThrows(
                DataIntegrityViolationException.class,
                () -> neighbors.saveAndFlush(
                        new VillageNeighbor(first, second, "Another description")
                )
        );
    }
}