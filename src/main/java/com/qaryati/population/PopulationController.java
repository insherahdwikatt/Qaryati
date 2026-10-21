package com.qaryati.population;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/villages/{villageId}/population-records")
public class PopulationController {
    private final PopulationService service;
    public PopulationController(PopulationService service) { this.service = service; }
    @GetMapping public PopulationPage search(@PathVariable @Positive Long villageId, @Valid @ModelAttribute PopulationSearch request) {
        return service.search(villageId, request);
    }
    @GetMapping("/{recordId}") public PopulationView get(@PathVariable @Positive Long villageId, @PathVariable @Positive Long recordId) {
        return service.get(villageId, recordId);
    }
    @GetMapping("/{recordId}/conflicts") public PopulationConflicts conflicts(@PathVariable @Positive Long villageId,
            @PathVariable @Positive Long recordId, @Valid @ModelAttribute PopulationSearch request) {
        return service.conflicts(villageId, recordId, request);
    }
    @PostMapping public ResponseEntity<PopulationView> create(@PathVariable @Positive Long villageId, @Valid @RequestBody PopulationRequest request) {
        PopulationView view = service.create(villageId, request);
        return created(villageId, view);
    }
    @PutMapping("/{recordId}") public PopulationView replace(@PathVariable @Positive Long villageId, @PathVariable @Positive Long recordId,
            @Valid @RequestBody PopulationEdit request) { return service.replace(villageId, recordId, request); }
    @PostMapping("/{recordId}/review") public PopulationView review(@PathVariable @Positive Long villageId, @PathVariable @Positive Long recordId,
            @Valid @RequestBody ReviewRequest request) { return service.review(villageId, recordId, request); }
    @PostMapping("/{recordId}/corrections") public ResponseEntity<PopulationView> correct(@PathVariable @Positive Long villageId,
            @PathVariable @Positive Long recordId, @Valid @RequestBody CorrectionRequest request) {
        return created(villageId, service.correct(villageId, recordId, request));
    }
    private ResponseEntity<PopulationView> created(Long villageId, PopulationView view) {
        Long id = ((PopulationView.Internal) view).id();
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/v1/villages/{villageId}/population-records/{id}").buildAndExpand(villageId, id).toUri()).body(view);
    }
}
