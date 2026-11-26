package com.qaryati.config;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

/** Guards the profile files against hard-coded secrets and unsafe production defaults. */
class ProfileConfigurationTest {

    private PropertySource<?> load(String file) throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(file, new ClassPathResource(file));
        assertEquals(1, sources.size(), file);
        return sources.getFirst();
    }

    private String value(PropertySource<?> source, String key) {
        Object value = source.getProperty(key);
        return value == null ? null : value.toString();
    }

    @ParameterizedTest
    @ValueSource(strings = {"application.yaml", "application-dev.yaml", "application-test.yaml", "application-prod.yaml"})
    void everyProfileFileExistsAndTakesThePasswordOnlyFromTheEnvironment(String file) throws IOException {
        String password = value(load(file), "spring.datasource.password");
        assertTrue(password == null || password.equals("${QARYATI_DB_PASSWORD:}") || password.equals("${QARYATI_DB_PASSWORD}"),
                file + " must not hard-code a database password");
    }

    @Test
    void productionRequiresConnectionSettingsAndSecureCookies() throws IOException {
        PropertySource<?> prod = load("application-prod.yaml");
        assertEquals("${QARYATI_DB_URL}", value(prod, "spring.datasource.url"));
        assertEquals("${QARYATI_DB_USERNAME}", value(prod, "spring.datasource.username"));
        assertEquals("${QARYATI_DB_PASSWORD}", value(prod, "spring.datasource.password"));
        assertEquals("${QARYATI_SESSION_COOKIE_SECURE:true}", value(prod, "server.servlet.session.cookie.secure"));
    }

    @Test
    void testProfileNeverDefinesADatabaseConnection() throws IOException {
        PropertySource<?> test = load("application-test.yaml");
        assertNull(value(test, "spring.datasource.url"));
        assertEquals("false", value(test, "QARYATI_PROVISION_ENABLED"));
    }
}
