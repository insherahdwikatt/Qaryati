package com.qaryati.economy;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface EconomicActivityRepository
        extends JpaRepository<EconomicActivity, Long>,
        JpaSpecificationExecutor<EconomicActivity> {

    Optional<EconomicActivity> findByIdAndVillageId(
            Long id,
            Long villageId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select activity
            from EconomicActivity activity
            where activity.id = :id
              and activity.villageId = :villageId
            """)
    Optional<EconomicActivity> findLockedByIdAndVillageId(
            @Param("id") Long id,
            @Param("villageId") Long villageId
    );
}