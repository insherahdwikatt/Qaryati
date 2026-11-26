package com.qaryati.geography;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.qaryati.shared.DataConflictException;
import com.qaryati.shared.ServiceUnavailableException;
import com.qaryati.village.VillageResponse;
import com.qaryati.village.VillageService;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

/**
 * Looks up coordinate suggestions for a village through the {@link GeocodingProvider} port and
 * lets an administrator apply one. Successful lookups (including empty ones) are cached in
 * Caffeine; failures are never cached. Suggestions are validated (coordinate ranges and the
 * configured regional bounds) before they are shown or applied. Provider problems become a 503
 * {@link ServiceUnavailableException}; they never propagate as unhandled errors.
 */
@Service
public class GeocodingService {
    private static final Logger log = LoggerFactory.getLogger(GeocodingService.class);

    private final GeocodingProvider provider;
    private final GeocodingProperties properties;
    private final VillageService villages;
    private final Cache<String, List<GeocodingCandidate>> cache;

    public GeocodingService(GeocodingProvider provider, GeocodingProperties properties, VillageService villages) {
        this.provider = provider;
        this.properties = properties;
        this.villages = villages;
        this.cache = Caffeine.newBuilder().maximumSize(properties.cacheMaxSize())
                .expireAfterWrite(properties.cacheTtl()).build();
    }

    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public GeocodeResponse suggest(Long villageId) {
        VillageResponse village = villages.getVillage(villageId);
        String query = village.nameAr();
        List<GeocodingCandidate> candidates = lookup(query);
        if (candidates.isEmpty() && village.nameEn() != null && !village.nameEn().isBlank()) {
            query = village.nameEn();
            candidates = lookup(query);
        }
        List<GeocodeResponse.Suggestion> suggestions = new ArrayList<>();
        for (GeocodingCandidate candidate : candidates) {
            suggestions.add(new GeocodeResponse.Suggestion(candidate.placeId(), candidate.displayName(),
                    candidate.latitude(), candidate.longitude(), candidate.category(), candidate.type(),
                    candidate.importance(), distanceKm(village, candidate)));
        }
        return new GeocodeResponse(village.id(), query, provider.name(), village.latitude(), village.longitude(),
                List.copyOf(suggestions));
    }

    /** Applies the provider's coordinates for a suggestion currently offered for this village. */
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public VillageResponse apply(Long villageId, ApplyGeocodeRequest request) {
        GeocodeResponse.Suggestion selected = suggest(villageId).suggestions().stream()
                .filter(suggestion -> suggestion.placeId().equals(request.placeId()))
                .findFirst()
                .orElseThrow(() -> new DataConflictException("The selected suggestion is not offered for this village."));
        return villages.applyCoordinates(villageId, selected.latitude(), selected.longitude(),
                provider.name() + ":" + selected.placeId());
    }

    private List<GeocodingCandidate> lookup(String text) {
        if (!properties.enabled()) {
            throw new ServiceUnavailableException("Geocoding is disabled.");
        }
        String key = provider.name() + "|" + text.strip().toLowerCase(Locale.ROOT);
        List<GeocodingCandidate> cached = cache.getIfPresent(key);
        if (cached != null) return cached;
        // Not computed inside the cache: a slow provider call (with retries) must not hold cache locks.
        List<GeocodingCandidate> fresh = validated(callProvider(text.strip()));
        cache.put(key, fresh);
        return fresh;
    }

    private List<GeocodingCandidate> callProvider(String text) {
        try {
            List<GeocodingCandidate> result = provider.search(text, properties.resultLimit());
            return result == null ? List.of() : result;
        } catch (ServiceUnavailableException unavailable) {
            throw unavailable;
        } catch (RuntimeException unexpected) {
            log.warn("Geocoding provider failed unexpectedly: {}", unexpected.getClass().getSimpleName());
            throw new ServiceUnavailableException(NominatimGeocodingProvider.UNAVAILABLE, unexpected);
        }
    }

    private List<GeocodingCandidate> validated(List<GeocodingCandidate> candidates) {
        return candidates.stream()
                .filter(candidate -> candidate != null && candidate.hasValidCoordinates())
                .filter(properties::withinBounds)
                .limit(properties.resultLimit())
                .toList();
    }

    static Double distanceKm(VillageResponse village, GeocodingCandidate candidate) {
        if (village.latitude() == null || village.longitude() == null) return null;
        double lat1 = Math.toRadians(village.latitude().doubleValue());
        double lat2 = Math.toRadians(candidate.latitude().doubleValue());
        double dLat = lat2 - lat1;
        double dLon = Math.toRadians(candidate.longitude().subtract(village.longitude()).doubleValue());
        double a = Math.pow(Math.sin(dLat / 2), 2) + Math.cos(lat1) * Math.cos(lat2) * Math.pow(Math.sin(dLon / 2), 2);
        double km = 6371.0088 * 2 * Math.asin(Math.min(1, Math.sqrt(a)));
        return BigDecimal.valueOf(km).setScale(3, java.math.RoundingMode.HALF_UP).doubleValue();
    }
}
