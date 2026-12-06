package com.qaryati.population;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;

public interface PopulationRepository extends JpaRepository<PopulationRecord, Long>, JpaSpecificationExecutor<PopulationRecord> {
    Optional<PopulationRecord> findByIdAndVillageId(Long id, Long villageId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PopulationRecord p where p.id = :id and p.villageId = :villageId")
    Optional<PopulationRecord> findLocked(Long id, Long villageId);
    boolean existsBySupersedesId(Long supersedesId);

    /**
     * Native SQL reporting query (CTE + window function + grouped aggregates), clearer in SQL than
     * in JPQL/Criteria. Only workflow-managed APPROVED claims without an APPROVED successor count;
     * pending, rejected and legacy evidence is excluded. For each village, the latest approved
     * reference year is chosen with RANK(); competing claims for that year are reported as a
     * low/high range rather than resolved. This is a read-only cross-module report joining
     * governorates and villages; it never writes those tables.
     */
    @Query(nativeQuery = true, value = """
            WITH current_claims AS (
                SELECT p.village_id, p.reference_year, p.population_value,
                       RANK() OVER (PARTITION BY p.village_id ORDER BY p.reference_year DESC) AS year_rank
                FROM population_records p
                WHERE p.workflow_managed
                  AND p.verification_status = 'APPROVED'
                  AND NOT EXISTS (
                      SELECT 1 FROM population_records s
                      WHERE s.supersedes_id = p.id AND s.verification_status = 'APPROVED')
            ),
            latest AS (
                SELECT village_id, MAX(reference_year) AS reference_year,
                       MIN(population_value) AS low, MAX(population_value) AS high
                FROM current_claims
                WHERE year_rank = 1
                GROUP BY village_id
            )
            SELECT g.id AS "governorateId", g.name_ar AS "nameAr", g.name_en AS "nameEn",
                   COUNT(v.id) AS "villageCount",
                   COUNT(l.village_id) AS "villagesWithApprovedPopulation",
                   COUNT(l.village_id) FILTER (WHERE l.low <> l.high) AS "villagesWithCompetingClaims",
                   COALESCE(SUM(l.low), 0) AS "latestPopulationLow",
                   COALESCE(SUM(l.high), 0) AS "latestPopulationHigh",
                   MIN(l.reference_year) AS "earliestReferenceYear",
                   MAX(l.reference_year) AS "latestReferenceYear"
            FROM governorates g
            LEFT JOIN villages v ON v.governorate_id = g.id AND
            """ + com.qaryati.village.PublicVillageVisibility.SQL + """

            LEFT JOIN latest l ON l.village_id = v.id
            GROUP BY g.id, g.name_ar, g.name_en
            ORDER BY g.id
            """)
    List<GovernoratePopulationSummary> summarizeByGovernorate();
}
