package com.qaryati.village;

import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VillageSourceRepository extends JpaRepository<VillageSource, Long> {
    List<VillageSource> findByVillageIdOrderBySourceIdAsc(Long villageId);
    Optional<VillageSource> findByVillageIdAndSourceId(Long villageId, Long sourceId);
}
