package com.qaryati.village;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/villages/{villageId}/sources")
public class VillageSourceController {
    private final VillageSourceService service;
    public VillageSourceController(VillageSourceService service) { this.service = service; }
    @GetMapping public List<VillageSourceResponse> list(@PathVariable @Positive Long villageId) { return service.list(villageId); }
    @PutMapping("/{sourceId}")
    public ResponseEntity<VillageSourceResponse> link(@PathVariable @Positive Long villageId, @PathVariable @Positive Long sourceId,
            @Valid @RequestBody VillageSourceRequest request) {
        var result = service.link(villageId, sourceId, request);
        return result.created() ? ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequestUri().build().toUri()).body(result.response())
                : ResponseEntity.ok(result.response());
    }
    @DeleteMapping("/{sourceId}")
    public ResponseEntity<Void> unlink(@PathVariable @Positive Long villageId, @PathVariable @Positive Long sourceId) {
        service.unlink(villageId, sourceId);
        return ResponseEntity.noContent().build();
    }
}
