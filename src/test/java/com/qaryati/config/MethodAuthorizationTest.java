package com.qaryati.config;

import com.qaryati.user.AuthController;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.junit.jupiter.api.Assertions.*;

/** Imports the actual production method-security switch and exercises managed proxies. */
@SpringJUnitConfig({MethodSecurityConfig.class, MethodAuthorizationTest.Probes.class, AuthController.class})
class MethodAuthorizationTest {
    @TestConfiguration(proxyBeanMethods = false)
    static class Probes {
        @Bean RoleAuthorizationProbe roleProbe() { return new RoleAuthorizationProbe(); }
    }

    @Autowired RoleAuthorizationProbe probe;
    @Autowired AuthController controller;

    @AfterEach
    void clearContext() { SecurityContextHolder.clearContext(); }

    void authenticate(String... authorities) {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "test-user", null, java.util.Arrays.stream(authorities).map(SimpleGrantedAuthority::new).toList()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"CONTRIBUTOR", "VERIFIER", "ADMINISTRATOR"})
    void eachRoleHasOnlyItsExplicitCapability(String role) {
        assertTrue(AopUtils.isAopProxy(probe));
        authenticate("ROLE_" + role);
        if (role.equals("CONTRIBUTOR")) assertEquals("contributor", probe.contributorOnly());
        else assertThrows(AccessDeniedException.class, probe::contributorOnly);
        if (role.equals("VERIFIER")) assertEquals("verifier", probe.verifierOnly());
        else assertThrows(AccessDeniedException.class, probe::verifierOnly);
        if (role.equals("ADMINISTRATOR")) assertEquals("administrator", probe.administratorOnly());
        else assertThrows(AccessDeniedException.class, probe::administratorOnly);
    }

    @Test
    void noAuthoritiesDoesNotGrantRoleCapabilitiesButCanReadOwnProfile() {
        authenticate();
        assertThrows(AccessDeniedException.class, probe::contributorOnly);
        assertThrows(AccessDeniedException.class, probe::verifierOnly);
        assertThrows(AccessDeniedException.class, probe::administratorOnly);
        assertEquals(List.of(), controller.me(SecurityContextHolder.getContext().getAuthentication()).roles());
    }

    @Test
    void multipleRolesCombineOnlyExplicitGrants() {
        authenticate("ROLE_CONTRIBUTOR", "ROLE_VERIFIER");
        assertEquals("contributor", probe.contributorOnly());
        assertEquals("verifier", probe.verifierOnly());
        assertThrows(AccessDeniedException.class, probe::administratorOnly);
    }

    @Test
    void bareOrUnknownAuthorityDoesNotAcquireARole() {
        authenticate("ADMINISTRATOR", "ROLE_UNKNOWN");
        assertThrows(AccessDeniedException.class, probe::administratorOnly);
        assertThrows(AccessDeniedException.class, probe::contributorOnly);
    }

    @Test
    void anonymousCallsCannotBypassControllerOrMethodGuards() {
        assertTrue(AopUtils.isAopProxy(controller));
        assertThrows(AuthenticationCredentialsNotFoundException.class, () -> controller.me(null));
        assertThrows(AuthenticationCredentialsNotFoundException.class, probe::administratorOnly);
    }
}
