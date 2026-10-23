package com.qaryati.village;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api/v1/villages/{villageId}/names")
public class VillageNameController {

    private final VillageNameService service;

    public VillageNameController(VillageNameService service) {
        this.service = service;
    }

    @GetMapping
    public List<VillageNameResponse> list(
            @PathVariable @Positive Long villageId
    ) {
        return service.list(villageId);
    }

    @PostMapping
    public ResponseEntity<VillageNameResponse> create(
            @PathVariable @Positive Long villageId,
            @Valid @RequestBody VillageNameRequest request
    ) {
        VillageNameResponse response = service.create(villageId, request);

        return ResponseEntity.created(
                ServletUriComponentsBuilder
                        .fromCurrentRequestUri()
                        .path("/{id}")
                        .buildAndExpand(response.id())
                        .toUri()
        ).body(response);
    }

    @PutMapping("/{id}")
    public VillageNameResponse replace(
            @PathVariable @Positive Long villageId,
            @PathVariable @Positive Long id,
            @Valid @RequestBody VillageNameRequest request
    ) {
        return service.replace(villageId, id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable @Positive Long villageId,
            @PathVariable @Positive Long id
    ) {
        service.delete(villageId, id);
        return ResponseEntity.noContent().build();
    }
}