package com.qaryati.config;

import com.qaryati.governorate.Governorate;
import com.qaryati.governorate.GovernorateController;
import com.qaryati.governorate.GovernorateService;
import com.qaryati.village.VillageController;
import com.qaryati.village.VillagePageResponse;
import com.qaryati.village.VillageResponse;
import com.qaryati.village.VillageService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;

import static org.hamcrest.Matchers.*;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** No database: real security filters, mocked services, and explicitly imported test-only routes. */
@WebMvcTest(controllers = {GovernorateController.class, VillageController.class})
@Import({SecurityConfig.class, ApiExceptionHandler.class, ApiExceptionHandlerTest.InputController.class,
        ApiExceptionHandlerTest.FrameworkRouteSecurity.class, MethodSecurityConfig.class,
        ApiExceptionHandlerTest.RoleController.class})
class ApiExceptionHandlerTest {
    @Autowired MockMvc mvc;
    @MockitoBean GovernorateService governorates;
    @MockitoBean VillageService villages;
    @MockitoBean org.springframework.security.core.userdetails.UserDetailsService users;

    @Test
    void emptyCollectionsStaySuccessful() throws Exception {
        when(governorates.getAllGovernorates()).thenReturn(List.of());
        when(villages.list(any())).thenReturn(page(List.of()));
        mvc.perform(get("/api/v1/governorates")).andExpect(status().isOk())
                .andExpect(content().json("[]"));
        mvc.perform(get("/api/v1/villages")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    private static VillagePageResponse page(List<VillageResponse> content) {
        return new VillagePageResponse(content, 0, 20, content.size(), content.isEmpty() ? 0 : 1,
                true, true, "id", "asc");
    }

    @Test
    void populatedCollectionsKeepTheirContracts() throws Exception {
        when(governorates.getAllGovernorates()).thenReturn(List.of(new Governorate("Arabic", "English")));
        when(villages.list(any())).thenReturn(page(List.of(new VillageResponse(
                1L, 2L, "Arabic", "English", null, null, null, null, null, null, null))));
        mvc.perform(get("/api/v1/governorates")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nameAr").value("Arabic"));
        mvc.perform(get("/api/v1/villages")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(1))
                .andExpect(jsonPath("$.content[0].governorateId").value(2));
    }

    @Test
    void bodyValidationIncludesFieldsWithoutRejectedValues() throws Exception {
        mvc.perform(post("/test-input").with(user("tester")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"\"}"))
                .andExpect(status().isBadRequest()).andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(400)).andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.instance").value("/test-input"))
                .andExpect(jsonPath("$.errors[0].field").value("name"))
                .andExpect(jsonPath("$.errors[0].message").isNotEmpty())
                .andExpect(jsonPath("$.errors[0].rejectedValue").doesNotExist());
    }

    @Test
    void methodValidationIncludesParameter() throws Exception {
        mvc.perform(get("/test-input").param("count", "0").with(user("tester")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("count"));
    }

    @Test
    void invalidTypeDoesNotEchoInput() throws Exception {
        mvc.perform(get("/test-input").param("count", "secret-value").with(user("tester")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.instance").value("/test-input"))
                .andExpect(content().string(not(containsString("secret-value"))));
    }

    @Test
    void missingParameterIsBadRequest() throws Exception {
        mvc.perform(get("/test-input").with(user("tester"))).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400)).andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @Test
    void malformedJsonIsSanitized() throws Exception {
        mvc.perform(post("/test-input").with(user("tester")).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{secret-value"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.status").value(400))
                .andExpect(content().string(not(containsString("secret-value"))));
    }

    @Test
    void unsupportedMediaTypePreservesAccept() throws Exception {
        mvc.perform(post("/test-input").with(user("tester")).with(csrf())
                .contentType(MediaType.TEXT_PLAIN).content("name"))
                .andExpect(status().isUnsupportedMediaType()).andExpect(header().exists("Accept"))
                .andExpect(jsonPath("$.status").value(415));
    }

    @Test
    void unacceptableResponseTypeIsProblemDetail() throws Exception {
        when(villages.list(any())).thenReturn(page(List.of()));
        mvc.perform(get("/api/v1/villages").accept(MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(406));
    }

    @Test
    void unsupportedMethodPreservesAllow() throws Exception {
        mvc.perform(put("/test-input").with(user("tester")).with(csrf()))
                .andExpect(status().isMethodNotAllowed()).andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.status").value(405)).andExpect(jsonPath("$.instance").value("/test-input"));
    }

    @Test
    void missingTestRouteIsSanitizedAfterSecurityAllowsIt() throws Exception {
        mvc.perform(get("/test-framework-missing").with(user("tester"))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404)).andExpect(jsonPath("$.instance").value("/test-framework-missing"));
    }

    @Test
    void unexpectedFailureIsSanitized() throws Exception {
        when(villages.list(any())).thenThrow(new IllegalStateException("SQL password=secret-value"));
        assertServerError();
    }

    @Test
    void unclassifiedDatabaseFailureIsNotAConflict() throws Exception {
        when(villages.list(any())).thenThrow(new DataIntegrityViolationException("SQL password=secret-value"));
        assertServerError();
    }

    private void assertServerError() throws Exception {
        mvc.perform(get("/api/v1/villages")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.detail").value("An unexpected server error occurred."))
                .andExpect(jsonPath("$.instance").value("/api/v1/villages"))
                .andExpect(content().string(not(containsString("SQL"))))
                .andExpect(content().string(not(containsString("secret-value"))))
                .andExpect(jsonPath("$.exception").doesNotExist()).andExpect(jsonPath("$.trace").doesNotExist());
    }

    @Test
    void securityStillRequiresAuthentication() throws Exception {
        mvc.perform(get("/test-input")).andExpect(status().isUnauthorized());
    }

    @Test
    void csrfStillProtectsUnsafeMethods() throws Exception {
        mvc.perform(post("/api/v1/villages").with(user("tester"))).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"CONTRIBUTOR", "VERIFIER", "ADMINISTRATOR", "NONE"})
    void methodRoleDenialsUseProblemDetailWithValidCsrf(String role) throws Exception {
        var principal = user("tester");
        if (role.equals("NONE")) principal.authorities(new org.springframework.security.core.GrantedAuthority[0]);
        else principal.roles(role);
        var result = mvc.perform(post("/test-role-check").with(principal).with(csrf()));
        if (role.equals("VERIFIER")) result.andExpect(status().isOk());
        else result.andExpect(status().isForbidden())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.type").value("about:blank"))
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.title").value("Forbidden"))
                .andExpect(jsonPath("$.instance").value("/test-role-check"))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(content().string(not(containsString("AccessDeniedException"))));
    }

    @RestController
    static class RoleController {
        /** A test-only capability, not a village/review permission or deployed endpoint. */
        @PostMapping("/test-role-check")
        @org.springframework.security.access.prepost.PreAuthorize("hasRole('VERIFIER')")
        public void verifierOnly() {}
    }

    @RestController
    static class InputController {
        record Input(@NotBlank String name) {}
        @PostMapping(value = "/test-input", consumes = "application/json")
        void body(@Valid @RequestBody Input input) {}
        @GetMapping("/test-input")
        int parameter(@RequestParam @Min(1) int count) { return count; }
    }

    /** Only this test slice admits these literal paths; the production chain still denies them. */
    @org.springframework.boot.test.context.TestConfiguration(proxyBeanMethods = false)
    static class FrameworkRouteSecurity {
        @org.springframework.context.annotation.Bean
        @org.springframework.core.annotation.Order(0)
        org.springframework.security.web.SecurityFilterChain frameworkRoutes(
                org.springframework.security.config.annotation.web.builders.HttpSecurity http,
                tools.jackson.databind.ObjectMapper mapper) {
            SecurityProblemSupport problems = new SecurityProblemSupport(mapper);
            http.securityMatcher("/test-input", "/test-framework-missing", "/test-role-check")
                    .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                    .exceptionHandling(errors -> errors.authenticationEntryPoint((request, response, exception) ->
                            problems.write(request, response, org.springframework.http.HttpStatus.UNAUTHORIZED,
                                    "Authentication is required."))
                            .accessDeniedHandler((request, response, exception) ->
                                    problems.write(request, response, org.springframework.http.HttpStatus.FORBIDDEN,
                                            "Access denied or CSRF token missing or invalid.")));
            return http.build();
        }
    }
}
