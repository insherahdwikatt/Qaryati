package com.qaryati.geography;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import com.qaryati.shared.DataConflictException;
import com.qaryati.shared.ServiceUnavailableException;
import com.qaryati.village.VillageResponse;
import com.qaryati.village.VillageService;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Service behaviour with a mocked provider: caching, validation, fallback and failure handling. */
class GeocodingServiceTest {
    static final VillageResponse VILLAGE = new VillageResponse(7L, null, "قرية اصطناعية", "Synthetic village",
            null, null, null, new BigDecimal("32.0"), new BigDecimal("35.0"), null, null);

    GeocodingProvider provider = mock(GeocodingProvider.class);
    VillageService villages = mock(VillageService.class);
    GeocodingService service;

    static GeocodingProperties properties(boolean enabled) {
        return new GeocodingProperties(enabled, "https://nominatim.test", "ua", "", Duration.ofSeconds(1),
                Duration.ofSeconds(1), 3, Duration.ofMillis(1), 2.0, Duration.ofMillis(4), Duration.ZERO,
                Duration.ofSeconds(1), Duration.ofHours(1), 100, 5, new BigDecimal("34.2"), new BigDecimal("33.4"),
                new BigDecimal("35.95"), new BigDecimal("29.4"));
    }

    static GeocodingCandidate candidate(String id, String lat, String lon) {
        return new GeocodingCandidate(id, "Place " + id, new BigDecimal(lat), new BigDecimal(lon), "place", "village", 0.5);
    }

    @BeforeEach
    void setUp() {
        when(provider.name()).thenReturn("nominatim");
        when(villages.getVillage(7L)).thenReturn(VILLAGE);
        service = new GeocodingService(provider, properties(true), villages);
    }

    @Test
    void returnsValidatedSuggestionsWithDistanceAndCachesTheLookup() {
        when(provider.search("قرية اصطناعية", 5)).thenReturn(List.of(
                candidate("1", "32.1", "35.1"),
                candidate("2", "40.0", "35.1"),   // outside the configured region
                candidate("3", "91.0", "35.1"))); // invalid latitude

        GeocodeResponse first = service.suggest(7L);
        GeocodeResponse second = service.suggest(7L);

        assertEquals(List.of("1"), first.suggestions().stream().map(GeocodeResponse.Suggestion::placeId).toList());
        assertEquals("nominatim", first.provider());
        assertEquals(14.0, first.suggestions().getFirst().distanceFromCurrentKm(), 1.0);
        assertEquals(first, second);
        verify(provider, times(1)).search(anyString(), anyInt());
    }

    @Test
    void fallsBackToTheEnglishNameWhenTheArabicNameHasNoResults() {
        when(provider.search("قرية اصطناعية", 5)).thenReturn(List.of());
        when(provider.search("Synthetic village", 5)).thenReturn(List.of(candidate("9", "31.9", "35.2")));
        GeocodeResponse response = service.suggest(7L);
        assertEquals("Synthetic village", response.query());
        assertEquals("9", response.suggestions().getFirst().placeId());
    }

    @Test
    void timeoutBecomesServiceUnavailableAndIsNotCached() {
        when(provider.search(anyString(), anyInt()))
                .thenThrow(new ServiceUnavailableException(NominatimGeocodingProvider.UNAVAILABLE))
                .thenReturn(List.of(candidate("1", "32.1", "35.1")));

        assertThrows(ServiceUnavailableException.class, () -> service.suggest(7L));
        assertEquals(1, service.suggest(7L).suggestions().size(), "a later call reaches the provider again");
        verify(provider, times(2)).search(anyString(), anyInt());
    }

    @Test
    void unexpectedProviderFailureNeverEscapesAsAnUnhandledError() {
        when(provider.search(anyString(), anyInt())).thenThrow(new IllegalStateException("provider bug"));
        ServiceUnavailableException failure = assertThrows(ServiceUnavailableException.class, () -> service.suggest(7L));
        assertEquals(NominatimGeocodingProvider.UNAVAILABLE, failure.getMessage());
    }

    @Test
    void nullProviderResultIsTreatedAsNoSuggestions() {
        when(provider.search(anyString(), anyInt())).thenReturn(null);
        assertTrue(service.suggest(7L).suggestions().isEmpty());
    }

    @Test
    void disabledGeocodingFailsWithoutCallingTheProvider() {
        GeocodingService disabled = new GeocodingService(provider, properties(false), villages);
        assertThrows(ServiceUnavailableException.class, () -> disabled.suggest(7L));
        verify(provider, never()).search(anyString(), anyInt());
    }

    @Test
    void applyUsesProviderCoordinatesForAnOfferedSuggestion() {
        when(provider.search(anyString(), anyInt())).thenReturn(List.of(candidate("1", "32.1", "35.1")));
        when(villages.applyCoordinates(eq(7L), any(), any(), any())).thenReturn(VILLAGE);

        service.apply(7L, new ApplyGeocodeRequest("1"));

        verify(villages).applyCoordinates(7L, new BigDecimal("32.1"), new BigDecimal("35.1"), "nominatim:1");
    }

    @Test
    void applyRejectsSuggestionsThatAreNotOffered() {
        when(provider.search(anyString(), anyInt())).thenReturn(List.of(candidate("1", "32.1", "35.1")));
        assertThrows(DataConflictException.class, () -> service.apply(7L, new ApplyGeocodeRequest("999")));
        verify(villages, never()).applyCoordinates(anyLong(), any(), any(), any());
    }
}
