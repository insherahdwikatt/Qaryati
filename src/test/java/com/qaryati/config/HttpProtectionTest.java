package com.qaryati.config;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/** CORS allow-list and rate limiting with real security filters; limits are lowered for the test. */
@SpringBootTest(properties = {
        "qaryati.cors.allowed-origins=https://app.example.test",
        "qaryati.rate-limit.enabled=true",
        "qaryati.rate-limit.login-capacity=3", "qaryati.rate-limit.login-period=1h",
        "qaryati.rate-limit.write-capacity=2", "qaryati.rate-limit.write-period=1h"})
@AutoConfigureMockMvc
@Import(com.qaryati.PostgresTestConfiguration.class)
class HttpProtectionTest {
    private static final String ALLOWED = "https://app.example.test";
    @Autowired MockMvc mvc;

    static RequestPostProcessor from(String ip) {
        return request -> { request.setRemoteAddr(ip); return request; };
    }

    @Test
    void preflightFromAnAllowedOriginPermitsCredentialsAndCsrfHeader() throws Exception {
        mvc.perform(options("/api/v1/villages").header("Origin", ALLOWED)
                        .header("Access-Control-Request-Method", "POST")
                        .header("Access-Control-Request-Headers", "content-type,x-csrf-token"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED))
                .andExpect(header().string("Access-Control-Allow-Credentials", "true"))
                .andExpect(header().string("Access-Control-Allow-Headers", containsStringIgnoringCase("x-csrf-token")));
        mvc.perform(get("/api/v1/villages").header("Origin", ALLOWED))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", ALLOWED))
                .andExpect(header().string("Access-Control-Expose-Headers", containsString("X-Request-Id")));
    }

    @Test
    void otherOriginsAreRejected() throws Exception {
        mvc.perform(options("/api/v1/villages").header("Origin", "https://evil.example.test")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Access-Control-Allow-Origin"));
        mvc.perform(get("/api/v1/villages").header("Origin", "https://evil.example.test"))
                .andExpect(status().isForbidden());
    }

    @Test
    void loginAttemptsAreLimitedPerClientIpWithProblemDetail() throws Exception {
        for (int i = 0; i < 3; i++) {
            mvc.perform(post("/api/v1/auth/login").with(from("10.1.0.1")).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .param("username", "nobody").param("password", "wrong")).andExpect(status().isForbidden());
        }
        mvc.perform(post("/api/v1/auth/login").with(from("10.1.0.1")).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("username", "nobody").param("password", "wrong"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().string("Retry-After", matchesPattern("[1-9][0-9]*")))
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(429))
                .andExpect(jsonPath("$.title").value("Too Many Requests"))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.instance").value("/api/v1/auth/login"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
        mvc.perform(post("/api/v1/auth/login").with(from("10.1.0.2")).contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .param("username", "nobody").param("password", "wrong")).andExpect(status().isForbidden());
    }

    @Test
    void writesAreLimitedButReadsAreNot() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/v1/villages").with(from("10.2.0.1"))).andExpect(status().isForbidden());
        }
        mvc.perform(delete("/api/v1/villages/1").with(from("10.2.0.1"))).andExpect(status().isTooManyRequests());
        for (int i = 0; i < 5; i++) {
            mvc.perform(get("/api/v1/villages").with(from("10.2.0.1"))).andExpect(status().isOk());
        }
    }
}
