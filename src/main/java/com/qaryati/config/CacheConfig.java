package com.qaryati.config;

import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

/**
 * Spring Cache backed by Caffeine (spring.cache.* properties). The cache advice is ordered just
 * outside the transaction advice, so @CacheEvict runs after a write transaction has committed and
 * a concurrent reader cannot re-cache pre-commit state. Only public, unauthenticated reads are
 * cached; nothing behind @PreAuthorize is cached.
 */
@Configuration(proxyBeanMethods = false)
@EnableCaching(order = Ordered.LOWEST_PRECEDENCE - 1)
public class CacheConfig {
    public static final String GOVERNORATES = "governorates";
    public static final String VILLAGE_DETAILS = "villageDetails";
}
