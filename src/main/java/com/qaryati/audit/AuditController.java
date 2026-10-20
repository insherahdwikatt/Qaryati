package com.qaryati.audit;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditController {
    private final AuditService service;
    public AuditController(AuditService service) { this.service = service; }
    @GetMapping public AuditPageResponse search(@Valid @ModelAttribute AuditSearch request) { return service.search(request); }
}
