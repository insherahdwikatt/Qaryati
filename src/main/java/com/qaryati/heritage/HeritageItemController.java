package com.qaryati.heritage;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/villages/{villageId}/heritage-items")
@Validated
public class HeritageItemController {

    private final HeritageItemService service;

    public HeritageItemController(HeritageItemService service) {
        this.service = service;
    }

    @GetMapping
    public HeritageItemPageResponse search(
            @PathVariable("villageId") @Positive Long villageId,
            @Valid @ModelAttribute HeritageItemSearch request
    ) {
        return service.search(villageId, request);
    }

    @GetMapping("/{id}")
    public HeritageItemResponse get(
            @PathVariable("villageId") @Positive Long villageId,
            @PathVariable("id") @Positive Long id
    ) {
        return service.get(villageId, id);
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<HeritageItemResponse> create(
            @PathVariable("villageId") @Positive Long villageId,
            @Valid @RequestBody HeritageItemRequest request
    ) {
        HeritageItemResponse response = service.create(villageId, request);

        var location = ServletUriComponentsBuilder
                .fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(response.id())
                .toUri();

        return ResponseEntity.created(location).body(response);
    }

    @PutMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    public HeritageItemResponse update(
            @PathVariable("villageId") @Positive Long villageId,
            @PathVariable("id") @Positive Long id,
            @Valid @RequestBody HeritageItemUpdateRequest request
    ) {
        return service.update(villageId, id, request);
    }

    @PostMapping("/{id}/review")
    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public HeritageItemResponse review(
            @PathVariable("villageId") @Positive Long villageId,
            @PathVariable("id") @Positive Long id,
            @Valid @RequestBody HeritageItemReviewRequest request
    ) {
        return service.review(villageId, id, request);
    }
}