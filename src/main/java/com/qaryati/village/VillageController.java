package com.qaryati.village;

import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/villages")
public class VillageController {

    private final VillageService villageService;

    public VillageController(VillageService villageService) {
        this.villageService = villageService;
    }

    @GetMapping
    public VillagePageResponse list(@Valid @ModelAttribute VillageListRequest request) {
        return villageService.list(request);
    }

    @GetMapping("/search")
    public VillagePageResponse search(@Valid @ModelAttribute VillageSearchRequest request) {
        return villageService.search(request);
    }

    @GetMapping("/suggest")
    public java.util.List<VillageSuggestionResponse> suggest(@Valid @ModelAttribute VillageSuggestRequest request) {
        return villageService.suggest(request);
    }

    @GetMapping("/{id}")
    public VillageResponse get(@PathVariable @Positive Long id) {
        return villageService.getVillage(id);
    }

    @PostMapping
    public ResponseEntity<VillageResponse> create(@Valid @RequestBody VillageRequest request) {
        VillageResponse response = villageService.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(response.id()).toUri()).body(response);
    }

    @PutMapping("/{id}")
    public VillageResponse replace(@PathVariable @Positive Long id, @Valid @RequestBody VillageRequest request) {
        return villageService.replace(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
        villageService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
