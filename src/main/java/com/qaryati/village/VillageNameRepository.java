package com.qaryati.village;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface VillageNameRepository
        extends JpaRepository<VillageName, Long> {

    List<VillageName> findByVillageIdOrderByIdAsc(Long villageId);

    Optional<VillageName> findByIdAndVillageId(Long id, Long villageId);

    boolean existsByVillageIdAndNameAndNameTypeAndIdNot(
            Long villageId,
            String name,
            String nameType,
            Long id
    );
}