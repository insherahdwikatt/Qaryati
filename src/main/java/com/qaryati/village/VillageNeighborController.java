package com.qaryati.village;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api/v1/villages/{villageId}/neighbors")
public class VillageNeighborController {

    private final VillageNeighborService service;

    public VillageNeighborController(VillageNeighborService service) {
        this.service = service;
    }

    @GetMapping
    public List<VillageNeighborResponse> list(
            @PathVariable @Positive Long villageId
    ) {
        return service.list(villageId);
    }

    @PutMapping("/{neighborVillageId}")
    public ResponseEntity<VillageNeighborResponse> link(
            @PathVariable @Positive Long villageId,
            @PathVariable @Positive Long neighborVillageId,
            @Valid @RequestBody VillageNeighborRequest request
    ) {
        VillageNeighborService.LinkResult result = service.link(
                villageId,
                neighborVillageId,
                request
        );

        if (result.created()) {
            return ResponseEntity.created(
                    ServletUriComponentsBuilder
                            .fromCurrentRequestUri()
                            .build()
                            .toUri()
            ).body(result.response());
        }

        return ResponseEntity.ok(result.response());
    }

    @DeleteMapping("/{neighborVillageId}")
    public ResponseEntity<Void> unlink(
            @PathVariable @Positive Long villageId,
            @PathVariable @Positive Long neighborVillageId
    ) {
        service.unlink(villageId, neighborVillageId);
        return ResponseEntity.noContent().build();
    }
}