package com.qaryati.facility;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface FacilityRepository
        extends JpaRepository<Facility, Long>,
        JpaSpecificationExecutor<Facility> {

    Optional<Facility> findByIdAndVillageId(
            Long id,
            Long villageId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select facility
            from Facility facility
            where facility.id = :id
              and facility.villageId = :villageId
            """)
    Optional<Facility> findLockedByIdAndVillageId(
            @Param("id") Long id,
            @Param("villageId") Long villageId
    );
}