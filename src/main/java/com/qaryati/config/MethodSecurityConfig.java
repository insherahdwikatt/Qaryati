package com.qaryati.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

/** Enables explicit @PreAuthorize checks on Spring-managed module entry points. */
@Configuration
@EnableMethodSecurity
public class MethodSecurityConfig {
}
