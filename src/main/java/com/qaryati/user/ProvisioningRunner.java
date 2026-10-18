package com.qaryati.user;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

@Component
public class ProvisioningRunner implements ApplicationRunner {
    private final Environment environment;
    private final AccountProvisioner provisioner;
    public ProvisioningRunner(Environment environment, AccountProvisioner provisioner) {
        this.environment = environment;
        this.provisioner = provisioner;
    }
    @Override
    public void run(ApplicationArguments args) {
        if (!environment.getProperty("QARYATI_PROVISION_ENABLED", Boolean.class, false)) return;
        provisioner.provision(environment.getProperty("QARYATI_PROVISION_USERNAME"),
                environment.getProperty("QARYATI_PROVISION_PASSWORD"),
                environment.getProperty("QARYATI_PROVISION_ROLE", "CONTRIBUTOR"));
    }
}
