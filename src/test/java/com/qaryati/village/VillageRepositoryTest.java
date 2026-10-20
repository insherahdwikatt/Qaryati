package com.qaryati.village;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@org.springframework.context.annotation.Import(com.qaryati.PostgresTestConfiguration.class)
class VillageRepositoryTest {

    @Autowired
    private VillageRepository villageRepository;

    @Test
    void findAllReadsVillagesFromDatabase() {
        assertNotNull(villageRepository);
        assertDoesNotThrow(() -> villageRepository.findAll());
    }
}
