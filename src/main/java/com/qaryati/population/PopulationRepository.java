package com.qaryati.population;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;

public interface PopulationRepository extends JpaRepository<PopulationRecord, Long>, JpaSpecificationExecutor<PopulationRecord> {
    Optional<PopulationRecord> findByIdAndVillageId(Long id, Long villageId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PopulationRecord p where p.id = :id and p.villageId = :villageId")
    Optional<PopulationRecord> findLocked(Long id, Long villageId);
    boolean existsBySupersedesId(Long supersedesId);
}
