package com.qaryati.source;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/source-references")
public class SourceReferenceController {
    private final SourceReferenceService service;
    public SourceReferenceController(SourceReferenceService service) { this.service = service; }
    @GetMapping public SourceReferenceService.ReferencePage search(@Valid @ModelAttribute SourceSearch request) {
        return service.search(request);
    }
}
