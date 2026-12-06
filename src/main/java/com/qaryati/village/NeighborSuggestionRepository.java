package com.qaryati.village;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Repository
public class NeighborSuggestionRepository {

    private final JdbcTemplate jdbc;

    public NeighborSuggestionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record VillageCoordinateRow(
            Long id,
            Long governorateId,
            String governorateNameAr,
            String nameAr,
            String nameEn,
            BigDecimal latitude,
            BigDecimal longitude
    ) {
    }

    public List<VillageCoordinateRow> findAllVisibleVillageCoordinates() {
        String sql = """
                SELECT v.id,
                       v.governorate_id,
                       g.name_ar AS governorate_name_ar,
                       v.name_ar,
                       v.name_en,
                       v.latitude,
                       v.longitude
                FROM villages v
                LEFT JOIN governorates g ON g.id = v.governorate_id
                WHERE
                """ + PublicVillageVisibility.SQL + """

                ORDER BY v.id
                """;
        return jdbc.query(sql, (rs, rowNum) -> new VillageCoordinateRow(
                rs.getLong("id"),
                rs.getObject("governorate_id", Long.class),
                rs.getString("governorate_name_ar"),
                rs.getString("name_ar"),
                rs.getString("name_en"),
                rs.getBigDecimal("latitude"),
                rs.getBigDecimal("longitude")
        ));
    }

    public Set<Long> findDocumentedNeighborIds(Long villageId) {
        List<Long> ids = jdbc.queryForList(
                "SELECT neighbor_village_id FROM village_neighbors WHERE village_id = ?",
                Long.class,
                villageId
        );
        return new HashSet<>(ids);
    }
}
