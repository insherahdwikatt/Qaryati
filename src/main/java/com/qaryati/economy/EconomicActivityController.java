package com.qaryati.economy;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/villages/{villageId}/economic-activities")
@Validated
public class EconomicActivityController {

    private final EconomicActivityService service;

    public EconomicActivityController(EconomicActivityService service) {
        this.service = service;
    }

    @GetMapping
    public EconomicActivityPageResponse search(
            @PathVariable("villageId") @Positive Long villageId,
            @Valid @ModelAttribute EconomicActivitySearch request
    ) {
        return service.search(villageId, request);
    }

    @GetMapping("/{id}")
    public EconomicActivityResponse get(
            @PathVariable("villageId") @Positive Long villageId,
            @PathVariable("id") @Positive Long id
    ) {
        return service.get(villageId, id);
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<EconomicActivityResponse> create(
            @PathVariable("villageId") @Positive Long villageId,
            @Valid @RequestBody EconomicActivityRequest request
    ) {
        EconomicActivityResponse response =
                service.create(villageId, request);

        var location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public EconomicActivityResponse update(
            @PathVariable("villageId") @Positive Long villageId,
            @PathVariable("id") @Positive Long id,
            @Valid @RequestBody EconomicActivityUpdateRequest request
    ) {
        return service.update(villageId, id, request);
    }

    @PostMapping("/{id}/review")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public EconomicActivityResponse review(
            @PathVariable("villageId") @Positive Long villageId,
            @PathVariable("id") @Positive Long id,
            @Valid @RequestBody EconomicActivityReviewRequest request
    ) {
        return service.review(villageId, id, request);
    }
}