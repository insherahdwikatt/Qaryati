package com.qaryati.village;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VillageNeighborRepository
        extends JpaRepository<VillageNeighbor, Long> {

    List<VillageNeighbor> findByVillageIdOrderByNeighborVillageIdAsc(
            Long villageId
    );

    Optional<VillageNeighbor> findByVillageIdAndNeighborVillageId(
            Long villageId,
            Long neighborVillageId
    );
}