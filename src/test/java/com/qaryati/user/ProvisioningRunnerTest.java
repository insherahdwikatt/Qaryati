package com.qaryati.user;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;
import static org.mockito.Mockito.*;

class ProvisioningRunnerTest {
    @Test
    void disabledByDefault() {
        AccountProvisioner provisioner = mock(AccountProvisioner.class);
        new ProvisioningRunner(new MockEnvironment(), provisioner).run(new DefaultApplicationArguments());
        verifyNoInteractions(provisioner);
    }

    @Test
    void explicitOptInUsesEnvironmentAndLeastPrivilegedDefaultRole() {
        AccountProvisioner provisioner = mock(AccountProvisioner.class);
        String password = java.util.UUID.randomUUID().toString();
        MockEnvironment environment = new MockEnvironment()
                .withProperty("QARYATI_PROVISION_ENABLED", "true")
                .withProperty("QARYATI_PROVISION_USERNAME", "local-user")
                .withProperty("QARYATI_PROVISION_PASSWORD", password);
        new ProvisioningRunner(environment, provisioner).run(new DefaultApplicationArguments());
        verify(provisioner).provision("local-user", password, "CONTRIBUTOR");
    }
}
