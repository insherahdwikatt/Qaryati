package com.qaryati.heritage;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface HeritageItemRepository
        extends JpaRepository<HeritageItem, Long>,
        JpaSpecificationExecutor<HeritageItem> {

    Optional<HeritageItem> findByIdAndVillageId(
            Long id,
            Long villageId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select item
            from HeritageItem item
            where item.id = :id
              and item.villageId = :villageId
            """)
    Optional<HeritageItem> findLockedByIdAndVillageId(
            @Param("id") Long id,
            @Param("villageId") Long villageId
    );
}