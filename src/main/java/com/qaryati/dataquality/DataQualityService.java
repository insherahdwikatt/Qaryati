
package com.qaryati.dataquality;

import com.qaryati.village.VillageRepository;
import com.qaryati.village.PublicVillageVisibility;
import com.qaryati.population.PopulationRepository;
import com.qaryati.history.HistoryEntryRepository;
import com.qaryati.heritage.HeritageItemRepository;
import com.qaryati.economy.EconomicActivityRepository;
import com.qaryati.facility.FacilityRepository;
import com.qaryati.shared.ResourceNotFoundException;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DataQualityService {

    private final VillageRepository villageRepository;
    private final PopulationRepository populationRepository;
    private final HistoryEntryRepository historyRepository;
    private final HeritageItemRepository heritageRepository;
    private final EconomicActivityRepository economyRepository;
    private final FacilityRepository facilityRepository;
    private final DataQualityCalculator calculator;

    public DataQualityService(
            VillageRepository villageRepository,
            PopulationRepository populationRepository,
            HistoryEntryRepository historyRepository,
            HeritageItemRepository heritageRepository,
            EconomicActivityRepository economyRepository,
            FacilityRepository facilityRepository,
            DataQualityCalculator calculator
    ) {
        this.villageRepository = villageRepository;
        this.populationRepository = populationRepository;
        this.historyRepository = historyRepository;
        this.heritageRepository = heritageRepository;
        this.economyRepository = economyRepository;
        this.facilityRepository = facilityRepository;
        this.calculator = calculator;
    }

    @Transactional(readOnly = true)
    public VillageDataQualityResponse analyze(Long villageId) {

        var village = villageRepository.findOne(
                PublicVillageVisibility.visible().and(
                        (root, query, cb) ->
                                cb.equal(root.get("id"), villageId)
                )
        ).orElseThrow(ResourceNotFoundException::new);

        boolean hasCoordinates =
                village.getLatitude() != null
                && village.getLongitude() != null;

        long populationCount = populationRepository.count(
                approvedEvidence(villageId, "managed", "status")
        );

        long historyCount = historyRepository.count(
                approvedEvidence(
                        villageId,
                        "workflowManaged",
                        "verificationStatus"
                )
        );

        long heritageCount = heritageRepository.count(
                approvedEvidence(
                        villageId,
                        "workflowManaged",
                        "verificationStatus"
                )
        );

        long economyCount = economyRepository.count(
                approvedEvidence(
                        villageId,
                        "workflowManaged",
                        "verificationStatus"
                )
        );

        long facilityCount = facilityRepository.count(
                approvedEvidence(
                        villageId,
                        "workflowManaged",
                        "verificationStatus"
                )
        );

        return calculator.calculate(
                villageId,
                hasCoordinates,
                populationCount,
                historyCount,
                heritageCount,
                economyCount,
                facilityCount
        );
    }

    private <T> Specification<T> approvedEvidence(
            Long villageId,
            String managedField,
            String statusField
    ) {
        return (root, query, cb) -> cb.and(
                cb.equal(root.get("villageId"), villageId),
                cb.isTrue(root.<Boolean>get(managedField)),
                cb.equal(root.get(statusField), "APPROVED")
        );
    }
}
