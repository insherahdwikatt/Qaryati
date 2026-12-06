package com.qaryati.recommendation;

import com.qaryati.village.PublicVillageVisibility;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Bulk read-only repository that retrieves feature profiles for all publicly visible villages
 * in a single CTE-aggregated SQL query, avoiding N+1 per-village queries and respecting
 * approved workflow-managed evidence and non-superseded population claims.
 */
@Repository
public class RecommendationRepository {

    private final JdbcTemplate jdbc;

    public RecommendationRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<VillageFeatureProfile> findAllVisibleProfiles() {
        String sql = """
                WITH economy AS (
                    SELECT village_id,
                           ARRAY_AGG(DISTINCT BTRIM(activity_type))
                               FILTER (WHERE activity_type IS NOT NULL AND BTRIM(activity_type) <> '') AS types
                    FROM economic_activities
                    WHERE workflow_managed = true
                      AND verification_status = 'APPROVED'
                    GROUP BY village_id
                ),
                heritage AS (
                    SELECT village_id,
                           ARRAY_AGG(DISTINCT BTRIM(item_type))
                               FILTER (WHERE item_type IS NOT NULL AND BTRIM(item_type) <> '') AS types
                    FROM heritage_items
                    WHERE workflow_managed = true
                      AND verification_status = 'APPROVED'
                    GROUP BY village_id
                ),
                facilities AS (
                    SELECT village_id,
                           ARRAY_AGG(DISTINCT BTRIM(facility_type))
                               FILTER (WHERE facility_type IS NOT NULL AND BTRIM(facility_type) <> '') AS types
                    FROM facilities
                    WHERE workflow_managed = true
                      AND verification_status = 'APPROVED'
                    GROUP BY village_id
                ),
                history AS (
                    SELECT village_id,
                           ARRAY_AGG(DISTINCT BTRIM(entry_type))
                               FILTER (WHERE entry_type IS NOT NULL AND BTRIM(entry_type) <> '') AS types
                    FROM history_entries
                    WHERE workflow_managed = true
                      AND verification_status = 'APPROVED'
                    GROUP BY village_id
                ),
                current_population AS (
                    SELECT p.village_id,
                           p.reference_year,
                           p.population_value,
                           p.comparison_context,
                           RANK() OVER (PARTITION BY p.village_id ORDER BY p.reference_year DESC) AS year_rank
                    FROM population_records p
                    WHERE p.workflow_managed = true
                      AND p.verification_status = 'APPROVED'
                      AND NOT EXISTS (
                          SELECT 1
                          FROM population_records s
                          WHERE s.supersedes_id = p.id
                            AND s.verification_status = 'APPROVED'
                      )
                ),
                latest_population AS (
                    SELECT village_id,
                           MAX(reference_year) AS latest_year,
                           MIN(population_value) AS pop_min,
                           MAX(population_value) AS pop_max,
                           COUNT(*) AS claim_count,
                           COUNT(DISTINCT comparison_context) AS context_count,
                           MIN(comparison_context) AS single_context
                    FROM current_population
                    WHERE year_rank = 1
                    GROUP BY village_id
                )
                SELECT v.id,
                       v.governorate_id,
                       g.name_ar AS governorate_name_ar,
                       g.name_en AS governorate_name_en,
                       v.name_ar,
                       v.name_en,
                       v.latitude,
                       v.longitude,
                       v.land_area_km2,
                       v.elevation_m,
                       e.types AS economy_types,
                       he.types AS heritage_types,
                       hi.types AS history_types,
                       f.types AS facility_types,
                       lp.latest_year,
                       lp.pop_min,
                       lp.pop_max,
                       lp.claim_count,
                       lp.context_count,
                       lp.single_context
                FROM villages v
                LEFT JOIN governorates g ON g.id = v.governorate_id
                LEFT JOIN economy e ON e.village_id = v.id
                LEFT JOIN heritage he ON he.village_id = v.id
                LEFT JOIN history hi ON hi.village_id = v.id
                LEFT JOIN facilities f ON f.village_id = v.id
                LEFT JOIN latest_population lp ON lp.village_id = v.id
                WHERE
                """ + PublicVillageVisibility.SQL + """

                ORDER BY v.id
                """;

        return jdbc.query(sql, (rs, rowNum) -> mapRow(rs));
    }

    private VillageFeatureProfile mapRow(ResultSet rs) throws SQLException {
        Long governorateId = rs.getObject("governorate_id", Long.class);
        Integer latestYear = rs.getObject("latest_year", Integer.class);
        VillageFeatureProfile.PopulationSnapshot population = null;

        if (latestYear != null) {
            long popMin = rs.getLong("pop_min");
            long popMax = rs.getLong("pop_max");
            int claimCount = rs.getInt("claim_count");
            int contextCount = rs.getInt("context_count");
            boolean competing = popMin != popMax || contextCount > 1;
            population = new VillageFeatureProfile.PopulationSnapshot(
                    latestYear,
                    competing ? null : popMin,
                    competing,
                    claimCount,
                    competing ? null : rs.getString("single_context")
            );
        }

        return new VillageFeatureProfile(
                rs.getLong("id"),
                governorateId,
                rs.getString("governorate_name_ar"),
                rs.getString("governorate_name_en"),
                rs.getString("name_ar"),
                rs.getString("name_en"),
                rs.getBigDecimal("latitude"),
                rs.getBigDecimal("longitude"),
                rs.getBigDecimal("land_area_km2"),
                rs.getBigDecimal("elevation_m"),
                readStringSet(rs, "economy_types"),
                readStringSet(rs, "heritage_types"),
                readStringSet(rs, "history_types"),
                readStringSet(rs, "facility_types"),
                population
        );
    }

    private Set<String> readStringSet(ResultSet rs, String column) throws SQLException {
        Array sqlArray = rs.getArray(column);
        if (sqlArray == null) {
            return Set.of();
        }
        try {
            Object raw = sqlArray.getArray();
            if (raw instanceof Object[] objects) {
                return Arrays.stream(objects)
                        .filter(java.util.Objects::nonNull)
                        .map(Object::toString)
                        .collect(java.util.stream.Collectors.toUnmodifiableSet());
            }
            return Set.of();
        } finally {
            sqlArray.free();
        }
    }
}
