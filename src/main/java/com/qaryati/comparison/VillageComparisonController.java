package com.qaryati.comparison;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/villages")
@Tag(name = "Comparison", description = "Side-by-side comparison of 2 to 4 villages with derived insights")
public class VillageComparisonController {

    private final VillageComparisonService comparisonService;

    public VillageComparisonController(VillageComparisonService comparisonService) {
        this.comparisonService = comparisonService;
    }

    @GetMapping("/compare")
    @Operation(
            summary = "Compare 2 to 4 villages",
            description = "Returns structured side-by-side profiles and derived insights "
                    + "(pairwise Haversine distances, indicative population density explicitly flagged as "
                    + "unverified for boundary/time-period alignment, same-context population growth, "
                    + "shared categories, and data coverage differences) using approved evidence only. "
                    + "Competing population claims are preserved without selecting a canonical value."
    )
    public VillageComparisonResponse compare(@Valid @ModelAttribute VillageCompareRequest request) {
        return comparisonService.compare(request.ids());
    }
}
