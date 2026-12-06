package com.qaryati.timeline;

import com.qaryati.village.PublicVillageVisibility;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public class VillageTimelineRepository {

    private final JdbcTemplate jdbc;

    public VillageTimelineRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record VisibleVillageHeader(Long id, String nameAr, String nameEn) {}

    public Optional<VisibleVillageHeader> findVisibleVillage(Long villageId) {
        String sql = "SELECT v.id, v.name_ar, v.name_en FROM villages v WHERE v.id = ? AND "
                + PublicVillageVisibility.SQL;
        List<VisibleVillageHeader> rows = jdbc.query(
                sql,
                (rs, rowNum) -> new VisibleVillageHeader(
                        rs.getLong("id"),
                        rs.getString("name_ar"),
                        rs.getString("name_en")
                ),
                villageId
        );
        return rows.stream().findFirst();
    }

    public List<VillageTimelineResponse.TimelineEvent> findDatedApprovedHistory(Long villageId) {
        String sql = """
                SELECT h.id,
                       h.entry_type,
                       h.title,
                       h.description,
                       h.event_date,
                       COALESCE(h.event_year, EXTRACT(YEAR FROM h.event_date)::INTEGER) AS effective_year,
                       h.verification_status,
                       s.id AS source_id,
                       s.title AS source_title,
                       s.source_type AS source_type,
                       s.publication_date AS source_pub_date
                FROM history_entries h
                JOIN sources s ON s.id = h.source_id
                WHERE h.village_id = ?
                  AND h.workflow_managed = true
                  AND h.verification_status = 'APPROVED'
                  AND (h.event_date IS NOT NULL OR h.event_year IS NOT NULL)
                ORDER BY effective_year ASC, h.event_date ASC NULLS FIRST, h.id ASC
                """;

        return jdbc.query(sql, (rs, rowNum) -> {
            LocalDate exactDate = rs.getObject("event_date", LocalDate.class);
            String precision = exactDate != null ? "EXACT_DATE" : "YEAR_ONLY";
            return new VillageTimelineResponse.TimelineEvent(
                    "HISTORY",
                    rs.getLong("id"),
                    rs.getInt("effective_year"),
                    exactDate,
                    precision,
                    rs.getString("verification_status"),
                    rs.getString("entry_type"),
                    rs.getString("title"),
                    rs.getString("description"),
                    null,
                    null,
                    null,
                    new VillageTimelineResponse.SourceSummary(
                            rs.getLong("source_id"),
                            rs.getString("source_title"),
                            rs.getString("source_type"),
                            rs.getObject("source_pub_date", LocalDate.class)
                    )
            );
        }, villageId);
    }

    public int countUndatedApprovedHistory(Long villageId) {
        Integer count = jdbc.queryForObject(
                """
                SELECT COUNT(*)
                FROM history_entries
                WHERE village_id = ?
                  AND workflow_managed = true
                  AND verification_status = 'APPROVED'
                  AND event_date IS NULL
                  AND event_year IS NULL
                """,
                Integer.class,
                villageId
        );
        return count == null ? 0 : count;
    }

    public List<VillageTimelineResponse.TimelineEvent> findEffectiveApprovedPopulation(Long villageId) {
        String sql = """
                SELECT p.id,
                       p.population_value,
                       p.reference_year,
                       p.reference_date,
                       p.comparison_context,
                       p.citation_details,
                       p.revision,
                       p.verification_status,
                       s.id AS source_id,
                       s.title AS source_title,
                       s.source_type AS source_type,
                       s.publication_date AS source_pub_date
                FROM population_records p
                JOIN sources s ON s.id = p.source_id
                WHERE p.village_id = ?
                  AND p.workflow_managed = true
                  AND p.verification_status = 'APPROVED'
                  AND NOT EXISTS (
                      SELECT 1
                      FROM population_records succ
                      WHERE succ.supersedes_id = p.id
                        AND succ.verification_status = 'APPROVED'
                  )
                ORDER BY p.reference_year ASC, p.reference_date ASC NULLS FIRST, p.id ASC
                """;

        return jdbc.query(sql, (rs, rowNum) -> {
            LocalDate exactDate = rs.getObject("reference_date", LocalDate.class);
            String precision = exactDate != null ? "EXACT_DATE" : "YEAR_ONLY";
            return new VillageTimelineResponse.TimelineEvent(
                    "POPULATION",
                    rs.getLong("id"),
                    rs.getInt("reference_year"),
                    exactDate,
                    precision,
                    rs.getString("verification_status"),
                    "population_record",
                    null,
                    rs.getString("citation_details"),
                    rs.getLong("population_value"),
                    rs.getString("comparison_context"),
                    rs.getInt("revision"),
                    new VillageTimelineResponse.SourceSummary(
                            rs.getLong("source_id"),
                            rs.getString("source_title"),
                            rs.getString("source_type"),
                            rs.getObject("source_pub_date", LocalDate.class)
                    )
            );
        }, villageId);
    }
}
