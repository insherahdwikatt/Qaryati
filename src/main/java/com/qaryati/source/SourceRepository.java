package com.qaryati.source;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;

public interface SourceRepository extends JpaRepository<Source, Long>, JpaSpecificationExecutor<Source> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Source s where s.id = :id")
    Optional<Source> findLockedById(Long id);
}
