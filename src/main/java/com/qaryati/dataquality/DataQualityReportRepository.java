
package com.qaryati.dataquality;

import com.qaryati.village.PublicVillageVisibility;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class DataQualityReportRepository {

    private final JdbcTemplate jdbc;

    public DataQualityReportRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record VillageCoverageRow(
            Long villageId,
            String nameAr,
            String nameEn,
            boolean hasCoordinates,
            long populationCount,
            long historyCount,
            long heritageCount,
            long economyCount,
            long facilityCount
    ) {
    }

    public List<VillageCoverageRow> findAllCoverage() {

        String sql = """
                WITH population AS (
                    SELECT village_id, COUNT(*) AS total
                    FROM population_records
                    WHERE workflow_managed = true
                    AND verification_status = 'APPROVED'
                    GROUP BY village_id
                ),
                history AS (
                    SELECT village_id, COUNT(*) AS total
                    FROM history_entries
                    WHERE workflow_managed = true
                    AND verification_status = 'APPROVED'
                    GROUP BY village_id
                ),
                heritage AS (
                    SELECT village_id, COUNT(*) AS total
                    FROM heritage_items
                    WHERE workflow_managed = true
                    AND verification_status = 'APPROVED'
                    GROUP BY village_id
                ),
                economy AS (
                    SELECT village_id, COUNT(*) AS total
                    FROM economic_activities
                    WHERE workflow_managed = true
                    AND verification_status = 'APPROVED'
                    GROUP BY village_id
                ),
                facility AS (
                    SELECT village_id, COUNT(*) AS total
                    FROM facilities
                    WHERE workflow_managed = true
                    AND verification_status = 'APPROVED'
                    GROUP BY village_id
                )
                SELECT
                    v.id,
                    v.name_ar,
                    v.name_en,
                    (v.latitude IS NOT NULL
                     AND v.longitude IS NOT NULL) AS has_coordinates,
                    COALESCE(p.total, 0) AS population_count,
                    COALESCE(h.total, 0) AS history_count,
                    COALESCE(he.total, 0) AS heritage_count,
                    COALESCE(e.total, 0) AS economy_count,
                    COALESCE(f.total, 0) AS facility_count
                FROM villages v
                LEFT JOIN population p ON p.village_id = v.id
                LEFT JOIN history h ON h.village_id = v.id
                LEFT JOIN heritage he ON he.village_id = v.id
                LEFT JOIN economy e ON e.village_id = v.id
                LEFT JOIN facility f ON f.village_id = v.id
                WHERE
                """ + PublicVillageVisibility.SQL + """
                
                ORDER BY v.id
                """;

        return jdbc.query(sql, (rs, rowNum) ->
                new VillageCoverageRow(
                        rs.getLong("id"),
                        rs.getString("name_ar"),
                        rs.getString("name_en"),
                        rs.getBoolean("has_coordinates"),
                        rs.getLong("population_count"),
                        rs.getLong("history_count"),
                        rs.getLong("heritage_count"),
                        rs.getLong("economy_count"),
                        rs.getLong("facility_count")
                )
        );
    }
}
