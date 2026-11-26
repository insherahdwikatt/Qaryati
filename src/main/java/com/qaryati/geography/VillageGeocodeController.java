package com.qaryati.geography;

import com.qaryati.village.VillageResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/villages/{villageId}/geocode")
public class VillageGeocodeController {
    private final GeocodingService geocoding;

    public VillageGeocodeController(GeocodingService geocoding) {
        this.geocoding = geocoding;
    }

    @GetMapping
    public GeocodeResponse suggest(@PathVariable @Positive Long villageId) {
        return geocoding.suggest(villageId);
    }

    @PostMapping("/apply")
    public VillageResponse apply(@PathVariable @Positive Long villageId, @Valid @RequestBody ApplyGeocodeRequest request) {
        return geocoding.apply(villageId, request);
    }
}
