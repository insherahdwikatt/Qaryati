package com.qaryati.village;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import jakarta.persistence.LockModeType;

import java.util.List;
import java.util.Optional;

public interface VillageRepository extends JpaRepository<Village, Long>, JpaSpecificationExecutor<Village> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Village v where v.id = :id")
    Optional<Village> findLockedById(Long id);

    /**
     * Native SQL: case-insensitive ILIKE across name_ar, name_en and every alternative name.
     * A LATERAL subquery picks one best match per village (prefix before substring, primary
     * names before alternatives), so a village is never duplicated. JPQL cannot express the
     * per-row LATERAL ranking. Callers pass already-escaped LIKE patterns (escape char '\').
     */
    @Query(nativeQuery = true, value = """
            SELECT v.id AS "id", v.governorate_id AS "governorateId",
                   v.name_ar AS "nameAr", v.name_en AS "nameEn",
                   m.name AS "matchedName", m.alternative AS "alternative"
            FROM villages v
            JOIN LATERAL (
                SELECT c.name, c.alternative
                FROM (
                    SELECT v.name_ar AS name, FALSE AS alternative
                    UNION ALL
                    SELECT v.name_en, FALSE WHERE v.name_en IS NOT NULL
                    UNION ALL
                    SELECT n.name, TRUE FROM village_names n WHERE n.village_id = v.id
                ) c
                WHERE c.name ILIKE :contains ESCAPE '\\'
                ORDER BY (c.name ILIKE :prefix ESCAPE '\\') DESC, c.alternative, c.name
                LIMIT 1
            ) m ON TRUE
            ORDER BY (m.name ILIKE :prefix ESCAPE '\\') DESC, v.name_ar, v.id
            LIMIT :limit
            """)
    List<VillageNameMatch> suggestByAnyName(String contains, String prefix, int limit);
}
