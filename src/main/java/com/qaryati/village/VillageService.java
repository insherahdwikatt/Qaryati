package com.qaryati.village;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;

@Service
public class VillageService {

    private final VillageRepository villageRepository;

    public VillageService(VillageRepository villageRepository) {
        this.villageRepository = villageRepository;
    }

    @Transactional(readOnly = true)
    public List<VillageResponse> getAllVillages() {
        return villageRepository.findAll().stream().map(VillageResponse::from).toList();
    }
}
