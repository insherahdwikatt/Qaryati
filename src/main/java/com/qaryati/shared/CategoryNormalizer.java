package com.qaryati.shared;

import java.util.Collection;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * Normalizes free-text evidence category tokens (e.g., {@code "Archaeological site"},
 * {@code "archaeological_site"}, {@code "ARCHAEOLOGICAL_SITE"}) into canonical snake_case
 * keys so cross-governorate datasets remain comparable without mutating stored text.
 */
public final class CategoryNormalizer {

    private static final Pattern SEPARATORS = Pattern.compile("[\\s_-]+");
    private static final Pattern EDGE_UNDERSCORES = Pattern.compile("^_+|_+$");

    private CategoryNormalizer() {
    }

    public static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        String collapsed = SEPARATORS.matcher(trimmed.toLowerCase(Locale.ROOT)).replaceAll("_");
        String cleaned = EDGE_UNDERSCORES.matcher(collapsed).replaceAll("");
        return cleaned.isEmpty() ? null : cleaned;
    }

    public static Set<String> normalizeAll(Collection<String> rawValues) {
        if (rawValues == null || rawValues.isEmpty()) {
            return Set.of();
        }
        TreeSet<String> normalized = new TreeSet<>();
        for (String raw : rawValues) {
            String key = normalize(raw);
            if (key != null) {
                normalized.add(key);
            }
        }
        return Collections.unmodifiableSet(normalized);
    }
}
