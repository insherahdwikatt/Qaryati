package com.qaryati.facility;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/villages/{villageId}/facilities")
@Validated
public class FacilityController {

    private final FacilityService service;

    public FacilityController(FacilityService service) {
        this.service = service;
    }

    @GetMapping
    public FacilityPageResponse search(
            @PathVariable("villageId") @Positive Long villageId,
            @Valid @ModelAttribute FacilitySearch request
    ) {
        return service.search(villageId, request);
    }

    @GetMapping("/{id}")
    public FacilityResponse get(
            @PathVariable("villageId") @Positive Long villageId,
            @PathVariable("id") @Positive Long id
    ) {
        return service.get(villageId, id);
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<FacilityResponse> create(
            @PathVariable("villageId") @Positive Long villageId,
            @Valid @RequestBody FacilityRequest request
    ) {
        FacilityResponse response = service.create(villageId, request);

        var location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public FacilityResponse update(
            @PathVariable("villageId") @Positive Long villageId,
            @PathVariable("id") @Positive Long id,
            @Valid @RequestBody FacilityUpdateRequest request
    ) {
        return service.update(villageId, id, request);
    }

    @PostMapping("/{id}/review")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public FacilityResponse review(
            @PathVariable("villageId") @Positive Long villageId,
            @PathVariable("id") @Positive Long id,
            @Valid @RequestBody FacilityReviewRequest request
    ) {
        return service.review(villageId, id, request);
    }
}