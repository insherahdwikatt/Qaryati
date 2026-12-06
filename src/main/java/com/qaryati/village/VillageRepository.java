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
     * Matching names are found first (one ILIKE per column, each servable by the pg_trgm GIN
     * indexes from V8), then DISTINCT ON keeps one best match per village (prefix before
     * substring, primary names before alternatives), so a village is never duplicated.
     * Cost follows the number of matches rather than the number of villages; see
     * docs/performance.md. Callers pass already-escaped LIKE patterns (escape char '\').
     */
    @Query(nativeQuery = true, value = """
            WITH candidates AS (
                SELECT v.id AS village_id, v.name_ar AS name, FALSE AS alternative
                FROM villages v WHERE v.name_ar ILIKE :contains ESCAPE '\\'
                UNION ALL
                SELECT v.id, v.name_en, FALSE
                FROM villages v WHERE v.name_en ILIKE :contains ESCAPE '\\'
                UNION ALL
                SELECT n.village_id, n.name, TRUE
                FROM village_names n WHERE n.name ILIKE :contains ESCAPE '\\'
            ), best AS (
                SELECT DISTINCT ON (c.village_id)
                       c.village_id, c.name, c.alternative,
                       (c.name ILIKE :prefix ESCAPE '\\') AS prefix_match
                FROM candidates c
                ORDER BY c.village_id, (c.name ILIKE :prefix ESCAPE '\\') DESC, c.alternative, c.name
            )
            SELECT v.id AS "id", v.governorate_id AS "governorateId",
                   v.name_ar AS "nameAr", v.name_en AS "nameEn",
                   b.name AS "matchedName", b.alternative AS "alternative"
            FROM best b
            JOIN villages v ON v.id = b.village_id
            WHERE
            """ + PublicVillageVisibility.SQL + """

            ORDER BY b.prefix_match DESC, v.name_ar, v.id
            LIMIT :limit
            """)
    List<VillageNameMatch> suggestByAnyName(String contains, String prefix, int limit);
}
