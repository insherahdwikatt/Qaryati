package com.qaryati.config;

import org.springframework.security.access.prepost.PreAuthorize;

/** Test-only capabilities: no production business permissions or endpoints are implied. */
public class RoleAuthorizationProbe {
    @PreAuthorize("hasRole('CONTRIBUTOR')")
    public String contributorOnly() { return "contributor"; }

    @PreAuthorize("hasRole('VERIFIER')")
    public String verifierOnly() { return "verifier"; }

    @PreAuthorize("hasRole('ADMINISTRATOR')")
    public String administratorOnly() { return "administrator"; }
}
