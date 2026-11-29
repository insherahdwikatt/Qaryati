package com.qaryati.starter;

import java.security.MessageDigest;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
public class StarterDatasetLoader {
    public record Loaded(StarterDataset data, String sha256) {}
    private final ObjectMapper mapper;
    public StarterDatasetLoader(ObjectMapper mapper) { this.mapper = mapper; }
    public Loaded load() {
        try (var input = new ClassPathResource("starter/palestinian-villages-v1.json").getInputStream()) {
            return parse(input.readAllBytes());
        } catch (Exception invalid) { throw new StarterImportException("Bundled starter dataset is invalid or unavailable; no import was performed."); }
    }
    Loaded parse(byte[] bytes) {
        try {
            StarterDataset data = mapper.readValue(bytes, StarterDataset.class);
            if (data.datasetKey() == null || data.curatedOn() == null || data.gaps() == null) throw new IllegalArgumentException();
            var governorates = keys(data.governorates().stream().map(StarterDataset.Governorate::key).toList());
            var sources = keys(data.sources().stream().map(StarterDataset.Source::key).toList());
            var villages = keys(data.villages().stream().map(StarterDataset.Village::key).toList());
            keys(data.populations().stream().map(StarterDataset.Population::key).toList());
            keys(data.heritage().stream().map(StarterDataset.Heritage::key).toList());
            for (var source : data.sources()) if (source.accessedOn() == null || source.section() == null) throw new IllegalArgumentException();
            for (var village : data.villages()) {
                if (!governorates.contains(village.governorate()) || village.evidence().isEmpty()) throw new IllegalArgumentException();
                for (var evidence : village.evidence()) if (!sources.contains(evidence.source()) || evidence.fields().isEmpty()) throw new IllegalArgumentException();
            }
            for (var claim : data.populations()) if (!villages.contains(claim.village()) || !sources.contains(claim.source())) throw new IllegalArgumentException();
            for (var claim : data.heritage()) if (!villages.contains(claim.village()) || !sources.contains(claim.source())) throw new IllegalArgumentException();
            // Canonical record serialization ignores JSON formatting/key order and CRLF/LF checkout
            // differences. A Windows-to-Linux rebuild must not look like a changed curated dataset.
            return new Loaded(data, HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(mapper.writeValueAsBytes(data))));
        } catch (Exception invalid) { throw new StarterImportException("Bundled starter dataset is invalid or unavailable; no import was performed."); }
    }
    private Set<String> keys(List<String> values) {
        Set<String> result = new HashSet<>();
        for (String key : values) if (key == null || !key.matches("[a-z0-9-]+") || !result.add(key)) throw new IllegalArgumentException();
        return result;
    }
}
