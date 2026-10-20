package com.qaryati.source;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
@RequestMapping("/api/v1/sources")
public class SourceController {
    private final SourceService service;
    public SourceController(SourceService service) { this.service = service; }
    @GetMapping public SourcePageResponse search(@Valid @ModelAttribute SourceSearch request) { return service.search(request); }
    @GetMapping("/{id}") public SourceResponse get(@PathVariable @Positive Long id) { return service.get(id); }
    @PostMapping public ResponseEntity<SourceResponse> create(@Valid @RequestBody SourceRequest request) {
        SourceResponse response = service.create(request);
        return ResponseEntity.created(ServletUriComponentsBuilder.fromCurrentRequestUri().path("/{id}")
                .buildAndExpand(response.id()).toUri()).body(response);
    }
    @PutMapping("/{id}") public SourceResponse replace(@PathVariable @Positive Long id, @Valid @RequestBody SourceRequest request) {
        return service.replace(id, request);
    }
    @DeleteMapping("/{id}") public ResponseEntity<Void> delete(@PathVariable @Positive Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
