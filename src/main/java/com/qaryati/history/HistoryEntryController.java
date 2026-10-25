package com.qaryati.history;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/villages/{villageId}/history-entries")
public class HistoryEntryController {

    private final HistoryEntryService service;

    public HistoryEntryController(HistoryEntryService service) {
        this.service = service;
    }

    @GetMapping
    public HistoryEntryPageResponse search(
            @PathVariable @Positive Long villageId,
            @Valid @ModelAttribute HistoryEntrySearch request
    ) {
        return service.search(villageId, request);
    }

    @GetMapping("/{id}")
    public HistoryEntryResponse get(
            @PathVariable @Positive Long villageId,
            @PathVariable @Positive Long id
    ) {
        return service.get(villageId, id);
    }

    @PostMapping
    public ResponseEntity<HistoryEntryResponse> create(
            @PathVariable @Positive Long villageId,
            @Valid @RequestBody HistoryEntryRequest request
    ) {
        HistoryEntryResponse response = service.create(villageId, request);

        return ResponseEntity.created(
                ServletUriComponentsBuilder
                        .fromCurrentRequestUri()
                        .path("/{id}")
                        .buildAndExpand(response.id())
                        .toUri()
        ).body(response);
    }

    @PutMapping("/{id}")
    public HistoryEntryResponse update(
            @PathVariable @Positive Long villageId,
            @PathVariable @Positive Long id,
            @Valid @RequestBody HistoryEntryUpdateRequest request
    ) {
        return service.update(villageId, id, request);
    }

    @PostMapping("/{id}/review")
    public HistoryEntryResponse review(
            @PathVariable @Positive Long villageId,
            @PathVariable @Positive Long id,
            @Valid @RequestBody HistoryEntryReviewRequest request
    ) {
        return service.review(villageId, id, request);
    }
}