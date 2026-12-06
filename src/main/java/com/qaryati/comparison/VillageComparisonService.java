package com.qaryati.comparison;

import com.qaryati.shared.ResourceNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Orchestrates read-only comparison of 2 to 4 publicly visible villages,
 * preserving caller order and rejecting unknown or synthetic demo villages with 404.
 */
@Service
public class VillageComparisonService {

    private final VillageComparisonRepository repository;
    private final VillageComparisonCalculator calculator;

    public VillageComparisonService(
            VillageComparisonRepository repository,
            VillageComparisonCalculator calculator
    ) {
        this.repository = repository;
        this.calculator = calculator;
    }

    @Transactional(readOnly = true)
    public VillageComparisonResponse compare(List<Long> villageIds) {
        Map<Long, VillageComparisonData> byId = repository.findComparisonDataByIds(villageIds);

        List<VillageComparisonData> ordered = new ArrayList<>(villageIds.size());
        for (Long id : villageIds) {
            VillageComparisonData village = byId.get(id);
            if (village == null) {
                throw new ResourceNotFoundException();
            }
            ordered.add(village);
        }

        return calculator.compare(ordered);
    }
}
