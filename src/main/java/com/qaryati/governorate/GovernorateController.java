package com.qaryati.governorate;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.http.ResponseEntity;

@RestController
@RequestMapping("/api/v1/governorates")
public class GovernorateController {

    private final GovernorateService governorateService;

    public GovernorateController(GovernorateService governorateService) {
        this.governorateService = governorateService;
    }

    @GetMapping
    public List<Governorate> getAllGovernorates() {
        return governorateService.getAllGovernorates();
    }

    @PostMapping
    public ResponseEntity<GovernorateResponse> create(@Valid @RequestBody GovernorateRequest request) {
        var result = governorateService.create(request);
        if (!result.created()) return ResponseEntity.ok(result.response());
        return ResponseEntity.status(201).body(result.response());
    }
}
