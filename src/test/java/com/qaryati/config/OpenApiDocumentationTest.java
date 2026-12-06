package com.qaryati.config;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Import(com.qaryati.PostgresTestConfiguration.class)
class OpenApiDocumentationTest {
    @Autowired MockMvc mvc;

    @Test
    void apiDocsArePublicAndDescribeAuthFlowSchemasAndErrors() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("Qaryati API"))
                .andExpect(jsonPath("$.info.description", containsString("GET /api/v1/auth/csrf")))
                .andExpect(jsonPath("$.components.securitySchemes.sessionCookie.in").value("cookie"))
                .andExpect(jsonPath("$.components.securitySchemes.csrfHeader.name").value("X-CSRF-TOKEN"))
                .andExpect(jsonPath("$.components.schemas.Problem.properties.requestId").exists())
                .andExpect(jsonPath("$.components.schemas.VillagePageResponse").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/login'].post.requestBody.content['application/x-www-form-urlencoded']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/auth/logout'].post.responses['204']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/villages'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/villages'].post.responses['403'].content['application/problem+json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/villages'].post.responses['429']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/villages'].post.security[0].csrfHeader").exists())
                .andExpect(jsonPath("$.paths['/api/v1/villages/{villageId}/geocode'].get.responses['503']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/villages/{villageId}/recommendations'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/villages/compare'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/villages/{villageId}/timeline'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/villages/{villageId}/neighbors/suggestions'].get").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/data-quality/report'].get.responses['403']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/admin/data-quality/report'].get.security[0].sessionCookie").exists());
    }

    @Test
    void swaggerUiIsServed() throws Exception {
        mvc.perform(get("/swagger-ui.html")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }
}
