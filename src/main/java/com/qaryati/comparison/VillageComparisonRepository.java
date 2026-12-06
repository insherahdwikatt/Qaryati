package com.qaryati.comparison;

import com.qaryati.village.PublicVillageVisibility;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Parameterized bulk read-only repository for village comparison.
 * Retrieves only the 2–4 requested visible villages and their approved workflow-managed
 * evidence using fixed-count {@code IN (:ids)} queries (zero N+1 queries):
 * <ol>
 *   <li>Visible villages + governorates ({@code villages LEFT JOIN governorates}) — returns early
 *       after 1 query when no requested IDs are visible.</li>
 *   <li>Total approved population record counts ({@code population_records}).</li>
 *   <li>Effective non-superseded approved population claims ({@code population_records JOIN sources}).</li>
 *   <li>Approved history entries ({@code history_entries}).</li>
 *   <li>Approved heritage items ({@code heritage_items}).</li>
 *   <li>Approved economic activities ({@code economic_activities}).</li>
 *   <li>Approved public facilities ({@code facilities}).</li>
 * </ol>
 * Total: 7 fixed queries for 2–4 visible villages (1 query when none match).
 */
@Repository
public class VillageComparisonRepository {

    private static final int MAX_HIGHLIGHTS = 5;

    private final NamedParameterJdbcTemplate jdbc;

    public VillageComparisonRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private record VillageBaseRow(
            Long villageId,
            Long governorateId,
            String governorateNameAr,
            String governorateNameEn,
            String nameAr,
            String nameEn,
            BigDecimal latitude,
            BigDecimal longitude,
            BigDecimal elevationM,
            BigDecimal landAreaKm2,
            String locationDescription
    ) {}

    private record HistoryAgg(long count, List<String> types, Integer minYear, Integer maxYear) {}
    private record ModuleAgg(long count, List<String> types, List<String> highlights) {}

    public Map<Long, VillageComparisonData> findComparisonDataByIds(List<Long> villageIds) {
        MapSqlParameterSource params = new MapSqlParameterSource("ids", villageIds);

        Map<Long, VillageBaseRow> baseRows = loadVisibleVillages(params);
        if (baseRows.isEmpty()) {
            return Map.of();
        }

        Map<Long, Long> totalPopCounts = loadTotalApprovedPopulationCounts(params);
        Map<Long, List<VillageComparisonResponse.PopulationClaimSummary>> effectivePopClaims =
                loadEffectiveApprovedPopulationClaims(params);
        Map<Long, HistoryAgg> historyByVillage = loadApprovedHistory(params);
        Map<Long, ModuleAgg> heritageByVillage = loadApprovedModule(
                params, "heritage_items", "item_type"
        );
        Map<Long, ModuleAgg> economyByVillage = loadApprovedModule(
                params, "economic_activities", "activity_type"
        );
        Map<Long, ModuleAgg> facilitiesByVillage = loadApprovedModule(
                params, "facilities", "facility_type"
        );

        Map<Long, VillageComparisonData> result = new LinkedHashMap<>();
        for (VillageBaseRow base : baseRows.values()) {
            Long id = base.villageId();
            HistoryAgg hist = historyByVillage.getOrDefault(id, new HistoryAgg(0, List.of(), null, null));
            ModuleAgg her = heritageByVillage.getOrDefault(id, new ModuleAgg(0, List.of(), List.of()));
            ModuleAgg eco = economyByVillage.getOrDefault(id, new ModuleAgg(0, List.of(), List.of()));
            ModuleAgg fac = facilitiesByVillage.getOrDefault(id, new ModuleAgg(0, List.of(), List.of()));

            result.put(id, new VillageComparisonData(
                    id,
                    base.governorateId(),
                    base.governorateNameAr(),
                    base.governorateNameEn(),
                    base.nameAr(),
                    base.nameEn(),
                    base.latitude(),
                    base.longitude(),
                    base.elevationM(),
                    base.landAreaKm2(),
                    base.locationDescription(),
                    totalPopCounts.getOrDefault(id, 0L),
                    effectivePopClaims.getOrDefault(id, List.of()),
                    hist.count(),
                    hist.types(),
                    hist.minYear(),
                    hist.maxYear(),
                    her.count(),
                    her.types(),
                    her.highlights(),
                    eco.count(),
                    eco.types(),
                    eco.highlights(),
                    fac.count(),
                    fac.types(),
                    fac.highlights()
            ));
        }
        return result;
    }

    private Map<Long, VillageBaseRow> loadVisibleVillages(MapSqlParameterSource params) {
        String sql = """
                SELECT v.id,
                       v.governorate_id,
                       g.name_ar AS governorate_name_ar,
                       g.name_en AS governorate_name_en,
                       v.name_ar,
                       v.name_en,
                       v.latitude,
                       v.longitude,
                       v.elevation_m,
                       v.land_area_km2,
                       v.location_description
                FROM villages v
                LEFT JOIN governorates g ON g.id = v.governorate_id
                WHERE v.id IN (:ids)
                  AND
                """ + PublicVillageVisibility.SQL;

        Map<Long, VillageBaseRow> map = new HashMap<>();
        jdbc.query(sql, params, rs -> {
            long id = rs.getLong("id");
            map.put(id, new VillageBaseRow(
                    id,
                    rs.getObject("governorate_id", Long.class),
                    rs.getString("governorate_name_ar"),
                    rs.getString("governorate_name_en"),
                    rs.getString("name_ar"),
                    rs.getString("name_en"),
                    rs.getBigDecimal("latitude"),
                    rs.getBigDecimal("longitude"),
                    rs.getBigDecimal("elevation_m"),
                    rs.getBigDecimal("land_area_km2"),
                    rs.getString("location_description")
            ));
        });
        return map;
    }

    private Map<Long, Long> loadTotalApprovedPopulationCounts(MapSqlParameterSource params) {
        String sql = """
                SELECT village_id, COUNT(*) AS total
                FROM population_records
                WHERE village_id IN (:ids)
                  AND workflow_managed = true
                  AND verification_status = 'APPROVED'
                GROUP BY village_id
                """;
        Map<Long, Long> counts = new HashMap<>();
        jdbc.query(sql, params, rs -> {
            counts.put(rs.getLong("village_id"), rs.getLong("total"));
        });
        return counts;
    }

    private Map<Long, List<VillageComparisonResponse.PopulationClaimSummary>> loadEffectiveApprovedPopulationClaims(
            MapSqlParameterSource params
    ) {
        String sql = """
                SELECT p.id,
                       p.village_id,
                       p.population_value,
                       p.reference_year,
                       p.reference_date,
                       p.comparison_context,
                       p.revision,
                       s.id AS source_id,
                       s.title AS source_title,
                       s.source_type AS source_type,
                       s.publication_date AS source_pub_date
                FROM population_records p
                JOIN sources s ON s.id = p.source_id
                WHERE p.village_id IN (:ids)
                  AND p.workflow_managed = true
                  AND p.verification_status = 'APPROVED'
                  AND NOT EXISTS (
                      SELECT 1
                      FROM population_records succ
                      WHERE succ.supersedes_id = p.id
                        AND succ.verification_status = 'APPROVED'
                  )
                ORDER BY p.village_id, p.reference_year ASC, p.reference_date ASC NULLS FIRST, p.id ASC
                """;

        Map<Long, List<VillageComparisonResponse.PopulationClaimSummary>> claimsByVillage = new HashMap<>();
        jdbc.query(sql, params, rs -> {
            long villageId = rs.getLong("village_id");
            var claim = new VillageComparisonResponse.PopulationClaimSummary(
                    rs.getLong("id"),
                    rs.getLong("population_value"),
                    rs.getInt("reference_year"),
                    rs.getObject("reference_date", LocalDate.class),
                    rs.getString("comparison_context"),
                    rs.getInt("revision"),
                    rs.getLong("source_id"),
                    rs.getString("source_title"),
                    rs.getString("source_type"),
                    rs.getObject("source_pub_date", LocalDate.class)
            );
            claimsByVillage.computeIfAbsent(villageId, k -> new ArrayList<>()).add(claim);
        });
        return claimsByVillage;
    }

    private Map<Long, HistoryAgg> loadApprovedHistory(MapSqlParameterSource params) {
        String sql = """
                SELECT village_id, entry_type, event_year
                FROM history_entries
                WHERE village_id IN (:ids)
                  AND workflow_managed = true
                  AND verification_status = 'APPROVED'
                ORDER BY village_id, id
                """;

        Map<Long, Long> counts = new HashMap<>();
        Map<Long, List<String>> types = new HashMap<>();
        Map<Long, Integer> minYears = new HashMap<>();
        Map<Long, Integer> maxYears = new HashMap<>();

        jdbc.query(sql, params, rs -> {
            long vid = rs.getLong("village_id");
            counts.merge(vid, 1L, Long::sum);
            String type = rs.getString("entry_type");
            if (type != null && !type.isBlank()) {
                types.computeIfAbsent(vid, k -> new ArrayList<>()).add(type);
            }
            Integer year = rs.getObject("event_year", Integer.class);
            if (year != null) {
                minYears.merge(vid, year, Math::min);
                maxYears.merge(vid, year, Math::max);
            }
        });

        Map<Long, HistoryAgg> out = new HashMap<>();
        for (Long vid : counts.keySet()) {
            out.put(vid, new HistoryAgg(
                    counts.get(vid),
                    types.getOrDefault(vid, List.of()),
                    minYears.get(vid),
                    maxYears.get(vid)
            ));
        }
        return out;
    }

    private Map<Long, ModuleAgg> loadApprovedModule(
            MapSqlParameterSource params,
            String tableName,
            String typeColumn
    ) {
        // Table and column names are internal constants from this repository, never client input.
        String sql = "SELECT village_id, " + typeColumn + " AS category, name "
                + "FROM " + tableName + " "
                + "WHERE village_id IN (:ids) "
                + "  AND workflow_managed = true "
                + "  AND verification_status = 'APPROVED' "
                + "ORDER BY village_id, id";

        Map<Long, Long> counts = new HashMap<>();
        Map<Long, List<String>> types = new HashMap<>();
        Map<Long, List<String>> highlights = new HashMap<>();

        jdbc.query(sql, params, rs -> {
            long vid = rs.getLong("village_id");
            counts.merge(vid, 1L, Long::sum);
            String category = rs.getString("category");
            if (category != null && !category.isBlank()) {
                types.computeIfAbsent(vid, k -> new ArrayList<>()).add(category);
            }
            String name = rs.getString("name");
            if (name != null && !name.isBlank()) {
                List<String> list = highlights.computeIfAbsent(vid, k -> new ArrayList<>());
                String trimmed = name.strip();
                if (list.size() < MAX_HIGHLIGHTS && !list.contains(trimmed)) {
                    list.add(trimmed);
                }
            }
        });

        Map<Long, ModuleAgg> out = new HashMap<>();
        for (Long vid : counts.keySet()) {
            out.put(vid, new ModuleAgg(
                    counts.get(vid),
                    types.getOrDefault(vid, List.of()),
                    highlights.getOrDefault(vid, List.of())
            ));
        }
        return out;
    }
}
