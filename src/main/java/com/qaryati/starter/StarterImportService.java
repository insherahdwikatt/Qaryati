package com.qaryati.starter;

import com.qaryati.audit.*;
import com.qaryati.heritage.*;
import com.qaryati.population.*;
import com.qaryati.source.*;
import com.qaryati.village.*;
import jakarta.validation.Validator;
import java.text.Normalizer;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/** Local integration adapter: reads for conservative matching, domain services for business writes. */
@Service
public class StarterImportService {
    public record Result(boolean alreadyImported, Map<String, Long> ids, List<String> notices) {}
    private static final Map<String, String> TABLES = Map.of("governorate", "governorates", "source", "sources",
            "village", "villages", "link", "village_sources", "population", "population_records", "heritage", "heritage_items");
    private final JdbcTemplate jdbc;
    private final VillageService villages;
    private final SourceService sources;
    private final VillageSourceService links;
    private final PopulationService populations;
    private final HeritageItemService heritage;
    private final AuditService audit;
    private final Validator validator;
    private final ObjectMapper mapper;
    public StarterImportService(JdbcTemplate jdbc, VillageService villages, SourceService sources, VillageSourceService links,
            PopulationService populations, HeritageItemService heritage, AuditService audit, Validator validator, ObjectMapper mapper) {
        this.jdbc = jdbc; this.villages = villages; this.sources = sources; this.links = links;
        this.populations = populations; this.heritage = heritage; this.audit = audit; this.validator = validator; this.mapper = mapper;
    }

    @Transactional
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public Result importDataset(StarterDatasetLoader.Loaded loaded) {
        // Existing tables have no global village/source identity uniqueness. Brief write locks close
        // find/create races with other importers AND API writers, without adding a schema/identity table.
        jdbc.execute("SET LOCAL lock_timeout = '5s'");
        jdbc.execute("LOCK TABLE governorates, sources, villages, village_sources, population_records, heritage_items IN SHARE ROW EXCLUSIVE MODE");
        StarterDataset data = loaded.data();
        var expected = expectedKeys(data);
        Map<String, String> receipt = findReceipt(data.datasetKey());
        if (receipt != null) {
            if (!loaded.sha256().equals(receipt.get("sha256"))) fail("Bundled dataset changed under the same key; review/version the dataset instead of overwriting local changes.");
            Map<String, Long> ids = new LinkedHashMap<>();
            for (String key : expected) {
                Long id;
                try { id = Long.valueOf(receipt.get(key)); } catch (RuntimeException malformed) { throw new StarterImportException("Starter receipt is incomplete; stop and reconcile it without deleting evidence."); }
                String table = TABLES.get(key.substring(0, key.indexOf(':')));
                if (jdbc.queryForObject("SELECT count(*) FROM " + table + " WHERE id = ?", Integer.class, id) != 1)
                    fail("Previously imported resource is missing: " + key + ". No automatic recreation or destructive recovery was attempted.");
                remember(ids, key, id);
            }
            return new Result(true, Collections.unmodifiableMap(ids), List.of("All recorded IDs still exist. Values, names, citations, owners and review decisions were left unchanged."));
        }

        Map<String, Long> ids = new LinkedHashMap<>(); List<String> notices = new ArrayList<>();
        for (var governorate : data.governorates()) remember(ids, "governorate:" + governorate.key(), governorate(governorate, notices));
        for (var source : data.sources()) remember(ids, "source:" + source.key(), source(source, notices));
        for (var village : data.villages()) {
            Long governorate = ids.get("governorate:" + village.governorate());
            long villageId = village(village, governorate, notices); remember(ids, "village:" + village.key(), villageId);
            // Multiple evidence sections for a source become one citation per village/source pair.
            Map<String, List<String>> sections = new LinkedHashMap<>();
            for (var evidence : village.evidence()) sections.computeIfAbsent(evidence.source(), key -> new ArrayList<>())
                    .add(String.join(",", evidence.fields()) + ": " + evidence.section());
            for (var evidence : sections.entrySet()) {
                Long sourceId = ids.get("source:" + evidence.getKey());
                var existing = jdbc.queryForList("SELECT id FROM village_sources WHERE village_id=? AND source_id=?", villageId, sourceId);
                long id;
                if (existing.isEmpty()) id = links.link(villageId, sourceId, new VillageSourceRequest(String.join("; ", evidence.getValue())
                        + "; curated access " + data.curatedOn())).response().id();
                else { id = unique(existing, "link:" + village.key() + ":" + evidence.getKey()); notices.add("Kept existing association citation: " + village.key() + ":" + evidence.getKey()); }
                remember(ids, "link:" + village.key() + ":" + evidence.getKey(), id);
            }
        }
        for (var population : data.populations()) {
            long villageId = ids.get("village:" + population.village()), sourceId = ids.get("source:" + population.source());
            PopulationRequest request = valid(new PopulationRequest(sourceId, population.populationValue(), population.referenceYear(), null,
                    population.comparisonContext(), population.section() + "; accessed " + data.curatedOn(), population.notes()));
            var existing = jdbc.queryForList("SELECT id, population_value, comparison_context, workflow_managed FROM population_records WHERE village_id=? AND source_id=? AND reference_year=? AND reference_date IS NULL AND supersedes_id IS NULL",
                    villageId, sourceId, population.referenceYear());
            long id;
            if (existing.isEmpty()) id = ((PopulationView.Internal) populations.create(villageId, request)).id();
            else {
                id = unique(existing, "population:" + population.key()); var row = existing.getFirst();
                if (!Objects.equals(row.get("population_value"), population.populationValue())
                        || !Objects.equals(row.get("comparison_context"), population.comparisonContext()) || !Boolean.TRUE.equals(row.get("workflow_managed")))
                    fail("Conflicting or legacy population observation: " + population.key() + ". Existing evidence was not modified.");
                notices.add("Kept existing population citation/ownership/review state: " + population.key());
            }
            remember(ids, "population:" + population.key(), id);
        }
        for (var item : data.heritage()) {
            long villageId = ids.get("village:" + item.village()), sourceId = ids.get("source:" + item.source());
            HeritageItemRequest request = valid(new HeritageItemRequest(sourceId, item.name(), item.itemType(),
                    item.description() + " [" + item.section() + "; accessed " + data.curatedOn() + "]", item.latitude(), item.longitude()));
            var matches = jdbc.queryForList("SELECT id, source_id FROM heritage_items WHERE village_id=? AND name=?", villageId, item.name());
            long id;
            if (matches.isEmpty()) id = heritage.create(villageId, request).id();
            else {
                id = unique(matches, "heritage:" + item.key());
                if (!Objects.equals(matches.getFirst().get("source_id"), sourceId)) fail("Conflicting heritage source: " + item.key());
                notices.add("Kept existing heritage content and review state: " + item.key());
            }
            remember(ids, "heritage:" + item.key(), id);
        }
        Map<String, String> after = new LinkedHashMap<>(); after.put("datasetKey", data.datasetKey()); after.put("sha256", loaded.sha256());
        ids.forEach((key, id) -> after.put(key, id.toString()));
        // A genuine successful import receipt, not fabricated domain verification/history. Nullable
        // target ID is intentional: this versioned offline dataset has a string key, not a DB entity.
        audit.record(AuditLog.Target.STARTER_DATASET, null, AuditLog.Action.CREATE, null, after);
        return new Result(false, Collections.unmodifiableMap(ids), List.copyOf(notices));
    }

    private Long governorate(StarterDataset.Governorate data, List<String> notices) {
        var matches = matching(jdbc.queryForList("SELECT id, name_ar, name_en FROM governorates"), names(data.nameAr(), data.nameEn(), data.aliases()));
        if (!matches.isEmpty()) { notices.add("Reused governorate: " + data.key()); return unique(matches, "governorate:" + data.key()); }
        // Governorates have no write service/API. This guarded adapter inserts only missing reference
        // names, resolves RETURNING id, and records the actual authenticated creation in this same TX.
        Long id = jdbc.queryForObject("INSERT INTO governorates(name_ar,name_en) VALUES (?,?) RETURNING id", Long.class, data.nameAr(), data.nameEn());
        audit.record(AuditLog.Target.GOVERNORATE, id, AuditLog.Action.CREATE, null, Map.of("nameAr", data.nameAr(), "nameEn", data.nameEn()));
        return id;
    }
    private Long source(StarterDataset.Source data, List<String> notices) {
        SourceRequest request = valid(new SourceRequest(data.title(), data.url().endsWith(".pdf") ? "report" : "website",
                data.organization(), data.url(), data.publicationDate(), data.citation()));
        var matches = jdbc.queryForList("SELECT id,title,author_or_organization,url FROM sources").stream()
                .filter(row -> url(data.url()).equals(url(row.get("url"))) || (Objects.equals(row.get("title"), data.title())
                        && Objects.equals(row.get("author_or_organization"), data.organization()))).toList();
        if (matches.isEmpty()) return sources.create(request).id();
        Long id = unique(matches, "source:" + data.key());
        if (!url(data.url()).equals(url(matches.getFirst().get("url")))) fail("Conflicting source URL: " + data.key());
        notices.add("Kept existing source metadata: " + data.key()); return id;
    }
    private Long village(StarterDataset.Village data, Long governorate, List<String> notices) {
        VillageRequest request = valid(new VillageRequest(governorate, data.nameAr(), data.nameEn(), data.nameOrigin(), data.localAffiliation(),
                data.locationDescription(), data.latitude(), data.longitude(), data.elevationM(), data.landAreaKm2()));
        var matches = matching(jdbc.queryForList("SELECT id, name_ar, name_en, governorate_id FROM villages"), names(data.nameAr(), data.nameEn(), data.aliases()));
        if (matches.isEmpty()) return villages.create(request).id();
        Long id = unique(matches, "village:" + data.key());
        if (!Objects.equals(matches.getFirst().get("governorate_id"), governorate)) fail("Conflicting village governorate: " + data.key());
        notices.add("Kept ALL existing village fields (curated optional values not applied): " + data.key()); return id;
    }
    private Map<String, String> findReceipt(String key) {
        Map<String, String> result = null;
        for (String json : jdbc.queryForList("SELECT change_summary FROM audit_logs WHERE entity_type='STARTER_DATASET' AND action='CREATE'", String.class)) {
            try {
                var after = mapper.readTree(json).get("after");
                if (after == null || !after.isObject() || !after.hasNonNull("datasetKey") || !after.get("datasetKey").isString())
                    fail("Malformed starter receipt; existing history was not changed.");
                if (!key.equals(after.get("datasetKey").asString())) continue;
                if (result != null) fail("Ambiguous starter receipts; stop and reconcile existing history.");
                result = new LinkedHashMap<>();
                for (var property : after.properties()) result.put(property.getKey(), property.getValue().asString());
            } catch (StarterImportException safe) { throw safe; }
            catch (RuntimeException invalid) { throw new StarterImportException("Malformed starter receipt; existing history was not changed."); }
        }
        return result;
    }
    private Set<String> expectedKeys(StarterDataset data) {
        Set<String> keys = new LinkedHashSet<>();
        data.governorates().forEach(x -> keys.add("governorate:" + x.key())); data.sources().forEach(x -> keys.add("source:" + x.key()));
        data.villages().forEach(x -> { keys.add("village:" + x.key()); x.evidence().forEach(e -> keys.add("link:" + x.key() + ":" + e.source())); });
        data.populations().forEach(x -> keys.add("population:" + x.key())); data.heritage().forEach(x -> keys.add("heritage:" + x.key())); return keys;
    }
    private List<Map<String, Object>> matching(List<Map<String, Object>> rows, Set<String> names) {
        return rows.stream().filter(row -> names.contains(normalize(row.get("name_ar"))) || names.contains(normalize(row.get("name_en")))).toList();
    }
    private Set<String> names(String ar, String en, List<String> aliases) {
        Set<String> result = new HashSet<>(); result.add(normalize(ar)); result.add(normalize(en)); aliases.forEach(x -> result.add(normalize(x))); return result;
    }
    private String normalize(Object value) {
        return value == null ? "" : Normalizer.normalize(value.toString(), Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replace("&", "and").replaceAll("[\\p{P}\\p{Z}\\s\\u0640\\u064b-\\u065f]", "");
    }
    private String url(Object value) { return value == null ? "" : value.toString().strip().replaceAll("/+$", ""); }
    private Long unique(List<Map<String, Object>> matches, String key) {
        if (matches.size() != 1) fail("Ambiguous match: " + key + ". No record was selected or overwritten.");
        return ((Number) matches.getFirst().get("id")).longValue();
    }
    private void remember(Map<String, Long> ids, String key, Long id) {
        String prefix = key.substring(0, key.indexOf(':') + 1);
        if (ids.entrySet().stream().anyMatch(entry -> entry.getKey().startsWith(prefix)
                && !entry.getKey().equals(key) && entry.getValue().equals(id)))
            fail("Ambiguous identity: multiple curated records match one existing resource: " + key);
        ids.put(key, id);
    }
    private <T> T valid(T request) {
        if (!validator.validate(request).isEmpty()) fail("Curated data violates existing API validation; no partial import was committed.");
        return request;
    }
    private void fail(String safe) { throw new StarterImportException(safe); }
}
