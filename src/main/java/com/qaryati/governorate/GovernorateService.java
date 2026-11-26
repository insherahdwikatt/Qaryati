package com.qaryati.governorate;

import com.qaryati.config.CacheConfig;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import com.qaryati.shared.ResourceNotFoundException;
import java.util.List;

@Service
public class GovernorateService {

    private final GovernorateRepository governorateRepository;

    public GovernorateService(GovernorateRepository governorateRepository) {
        this.governorateRepository = governorateRepository;
    }

    /** Cached: governorates have no write API, so entries refresh through the cache TTL. */
    @Cacheable(CacheConfig.GOVERNORATES)
    public List<Governorate> getAllGovernorates() {
        return List.copyOf(governorateRepository.findAll());
    }

    /** Module entry point for resolving an optional village affiliation. */
    public Governorate getRequiredGovernorate(Long id) {
        return governorateRepository.findById(id).orElseThrow(ResourceNotFoundException::new);
    }
}
