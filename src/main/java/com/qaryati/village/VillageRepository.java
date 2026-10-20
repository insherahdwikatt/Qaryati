package com.qaryati.village;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface VillageRepository extends JpaRepository<Village, Long>, JpaSpecificationExecutor<Village> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Village v where v.id = :id")
    Optional<Village> findLockedById(Long id);
}
