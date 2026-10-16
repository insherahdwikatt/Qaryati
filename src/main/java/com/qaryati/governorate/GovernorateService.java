package com.qaryati.governorate;

import org.springframework.stereotype.Service;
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
}
