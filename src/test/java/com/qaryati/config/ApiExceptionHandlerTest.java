package com.qaryati.config;

import com.qaryati.governorate.Governorate;
import com.qaryati.governorate.GovernorateController;
import com.qaryati.governorate.GovernorateService;
import com.qaryati.village.VillageController;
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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** No database: real security filters, mocked services, and explicitly imported test-only routes. */
@WebMvcTest(controllers = {GovernorateController.class, VillageController.class})
@Import({SecurityConfig.class, ApiExceptionHandler.class, ApiExceptionHandlerTest.InputController.class})
class ApiExceptionHandlerTest {
    @Autowired MockMvc mvc;
    @MockitoBean GovernorateService governorates;
    @MockitoBean VillageService villages;
    @MockitoBean org.springframework.security.core.userdetails.UserDetailsService users;

    @ParameterizedTest
    @ValueSource(strings = {"governorates", "villages"})
    void emptyCollectionsStaySuccessful(String resource) throws Exception {
        when(governorates.getAllGovernorates()).thenReturn(List.of());
        when(villages.getAllVillages()).thenReturn(List.of());
        mvc.perform(get("/api/v1/" + resource)).andExpect(status().isOk())
                .andExpect(content().json("[]"));
    }

    @Test
    void populatedCollectionsKeepTheirContracts() throws Exception {
        when(governorates.getAllGovernorates()).thenReturn(List.of(new Governorate("Arabic", "English")));
        when(villages.getAllVillages()).thenReturn(List.of(new VillageResponse(
                1L, 2L, "Arabic", "English", null, null, null, null, null, null, null)));
        mvc.perform(get("/api/v1/governorates")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nameAr").value("Arabic"));
        mvc.perform(get("/api/v1/villages")).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$[0].governorateId").value(2));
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
        mvc.perform(get("/api/v1/villages").accept(MediaType.APPLICATION_XML))
                .andExpect(status().isNotAcceptable())
                .andExpect(content().contentTypeCompatibleWith("application/problem+json"))
                .andExpect(jsonPath("$.status").value(406));
    }

    @Test
    void unsupportedMethodPreservesAllow() throws Exception {
        mvc.perform(post("/api/v1/villages").with(user("tester")).with(csrf()))
                .andExpect(status().isMethodNotAllowed()).andExpect(header().string("Allow", containsString("GET")))
                .andExpect(jsonPath("$.status").value(405)).andExpect(jsonPath("$.instance").value("/api/v1/villages"));
    }

    @Test
    void unknownRouteIsSanitizedAfterSecurityAllowsIt() throws Exception {
        mvc.perform(get("/api/v1/unknown").with(user("tester"))).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404)).andExpect(jsonPath("$.instance").value("/api/v1/unknown"));
    }

    @Test
    void unexpectedFailureIsSanitized() throws Exception {
        when(villages.getAllVillages()).thenThrow(new IllegalStateException("SQL password=secret-value"));
        assertServerError();
    }

    @Test
    void unclassifiedDatabaseFailureIsNotAConflict() throws Exception {
        when(villages.getAllVillages()).thenThrow(new DataIntegrityViolationException("SQL password=secret-value"));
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

    @RestController
    static class InputController {
        record Input(@NotBlank String name) {}
        @PostMapping(value = "/test-input", consumes = "application/json")
        void body(@Valid @RequestBody Input input) {}
        @GetMapping("/test-input")
        int parameter(@RequestParam @Min(1) int count) { return count; }
    }
}
