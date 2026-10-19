package com.qaryati.governorate;

import org.springframework.stereotype.Service;
import com.qaryati.shared.ResourceNotFoundException;
import java.util.List;

@Service
public class GovernorateService {

    private final GovernorateRepository governorateRepository;

    public GovernorateService(GovernorateRepository governorateRepository) {
        this.governorateRepository = governorateRepository;
    }

    public List<Governorate> getAllGovernorates() {
        return governorateRepository.findAll();
    }

    /** Module entry point for resolving an optional village affiliation. */
    public Governorate getRequiredGovernorate(Long id) {
        return governorateRepository.findById(id).orElseThrow(ResourceNotFoundException::new);
    }
}
