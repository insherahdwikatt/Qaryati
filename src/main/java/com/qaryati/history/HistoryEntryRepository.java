package com.qaryati.history;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface HistoryEntryRepository
        extends JpaRepository<HistoryEntry, Long>,
        JpaSpecificationExecutor<HistoryEntry> {

    Optional<HistoryEntry> findByIdAndVillageId(
            Long id,
            Long villageId
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select entry
            from HistoryEntry entry
            where entry.id = :id
              and entry.villageId = :villageId
            """)
    Optional<HistoryEntry> findLockedByIdAndVillageId(
            Long id,
            Long villageId
    );
}