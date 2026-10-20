package com.qaryati.governorate;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.assertNotNull;

@SpringBootTest(properties = "QARYATI_PROVISION_ENABLED=false")
@org.springframework.context.annotation.Import(com.qaryati.PostgresTestConfiguration.class)
class GovernorateRepositoryTest {

    @Autowired
    private GovernorateRepository governorateRepository;

    @Test
    void findAllReadsFromDatabase() {
        assertNotNull(governorateRepository.findAll());
    }
}
