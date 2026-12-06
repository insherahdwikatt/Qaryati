package com.qaryati.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.ArraySchema;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.ObjectSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.media.StringSchema;
import io.swagger.v3.oas.models.parameters.Parameter;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.tags.Tag;
import java.util.List;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3 description served at /v3/api-docs and rendered by Swagger UI at /swagger-ui.html.
 * Documents the session + CSRF authentication flow (including the filter-implemented login and
 * logout endpoints that have no controller), and the shared RFC 9457 ProblemDetail error format.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {
    static final String SESSION = "sessionCookie";
    static final String CSRF = "csrfHeader";
    static final String PROBLEM = "#/components/schemas/Problem";
    private static final String PROBLEM_JSON = "application/problem+json";

    private static final String DESCRIPTION = """
            API for reliable, source-backed information about Palestinian villages.

            ## Authentication flow (session cookie + CSRF)
            Reads of public data need no authentication. Every **POST, PUT and DELETE** (including
            login and logout) needs a session cookie **and** a matching CSRF token.

            1. `GET /api/v1/auth/csrf` → `{headerName, parameterName, token}` and a `JSESSIONID` cookie.
            2. `POST /api/v1/auth/login` as `application/x-www-form-urlencoded` (`username`, `password`)
               with header `X-CSRF-TOKEN: <token>`. Success returns `{username, roles}` and a **new**
               session cookie (session fixation protection).
            3. Call `GET /api/v1/auth/csrf` **again**: login rotates the token.
            4. Send the cookie on every request and `X-CSRF-TOKEN` on every unsafe request.
            5. `POST /api/v1/auth/logout` (with CSRF) → 204 and the session is invalidated.

            In Swagger UI the browser keeps the cookie automatically (same origin). Paste the token
            from step 1/3 into **Authorize → csrfHeader** before trying write operations.
            Sessions expire after the configured idle timeout (30 minutes by default).

            ## Errors
            Every error is `application/problem+json` (RFC 9457) with `type`, `title`, `status`,
            `detail`, `instance` (path without query) and `requestId` (also returned in the
            `X-Request-Id` header). Validation errors add `errors: [{field, message}]`.
            401 = not authenticated; 403 = role/ownership denial **or** missing/invalid CSRF token;
            409 = conflict or stale `expectedVersion`; 429 = rate limited (see `Retry-After`);
            503 = an external dependency (geocoding) is unavailable.
            """;

    @Bean
    OpenAPI qaryatiOpenApi() {
        return new OpenAPI()
                .info(new Info().title("Qaryati API").version("v1").description(DESCRIPTION))
                .addTagsItem(new Tag().name("Authentication").description("Session login, CSRF tokens and logout"))
                .components(new Components()
                        .addSecuritySchemes(SESSION, new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.COOKIE).name("JSESSIONID")
                                .description("Server-side session created by POST /api/v1/auth/login."))
                        .addSecuritySchemes(CSRF, new SecurityScheme().type(SecurityScheme.Type.APIKEY)
                                .in(SecurityScheme.In.HEADER).name("X-CSRF-TOKEN")
                                .description("Token from GET /api/v1/auth/csrf; refresh it after login."))
                        .addSchemas("Problem", problemSchema())
                        .addSchemas("ValidationError", new ObjectSchema()
                                .addProperty("field", new StringSchema().example("nameAr"))
                                .addProperty("message", new StringSchema().example("Must not be blank."))))
                .path("/api/v1/auth/login", new PathItem().post(loginOperation()))
                .path("/api/v1/auth/logout", new PathItem().post(new Operation()
                        .tags(List.of("Authentication")).operationId("logout")
                        .summary("Invalidate the current session")
                        .addParametersItem(csrfParameter())
                        .responses(new ApiResponses()
                                .addApiResponse("204", new ApiResponse().description("Logged out; cookie expired"))
                                .addApiResponse("403", problem("Missing or invalid CSRF token")))));
    }

    /** Adds the shared error responses and the write-security requirement to every operation. */

@Bean
OpenApiCustomizer problemResponsesCustomizer() {

    return openApi -> openApi.getPaths().forEach(
        (path, item) -> item.readOperationsMap().forEach(
            (method, operation) -> {

                ApiResponses responses =
                        operation.getResponses() == null
                                ? new ApiResponses()
                                : operation.getResponses();

                boolean unsafe =
                        method != PathItem.HttpMethod.GET &&
                        method != PathItem.HttpMethod.HEAD;

                boolean registration =
                        method == PathItem.HttpMethod.POST &&
                        path.equals("/api/v1/auth/register");

                boolean login =
                        path.equals("/api/v1/auth/login");

                boolean administratorRead =
                        method == PathItem.HttpMethod.GET &&
                        (
                            path.equals("/api/v1/audit-logs") ||
                            path.equals("/api/v1/sources") ||
                            path.startsWith("/api/v1/sources/") ||
                            path.endsWith("/sources") ||
                            path.endsWith("/geocode") ||
                            path.equals("/api/v1/admin/data-quality/report")
                        );

                boolean authenticatedRead =
                        method == PathItem.HttpMethod.GET &&
                        (
                            path.equals("/api/v1/auth/me") ||
                            path.equals("/api/v1/source-references")
                        );

                responses.putIfAbsent(
                        "400",
                        problem("Invalid request, parameters or body")
                );

                responses.putIfAbsent(
                        "500",
                        problem("Unexpected server error (sanitized)")
                );

                if (registration) {

                    operation.setTags(
                            List.of("Authentication")
                    );

                    operation.setSummary(
                            "Register a new contributor account"
                    );

                    operation.setDescription(
                            "Public registration. No prior login is required. "
                            + "Obtain a session cookie and CSRF token from "
                            + "GET /api/v1/auth/csrf first. "
                            + "New users receive the CONTRIBUTOR role only. "
                            + "Registration does not automatically log in the user."
                    );

                    operation.setSecurity(List.of());

                    operation.addParametersItem(
                            csrfParameter()
                    );

                    responses.remove("200");

                    responses.addApiResponse(
                            "201",
                            new ApiResponse()
                                    .description(
                                            "Contributor account created"
                                    )
                                    .content(
                                            new Content().addMediaType(
                                                    "application/json",
                                                    new MediaType().schema(
                                                            new Schema<>()
                                                                    .$ref(
                                                                        "#/components/schemas/CurrentUserResponse"
                                                                    )
                                                    )
                                            )
                                    )
                    );

                    responses.putIfAbsent(
                            "403",
                            problem("Missing or invalid CSRF token")
                    );

                    responses.putIfAbsent(
                            "409",
                            problem("Username or data conflict")
                    );

                    responses.putIfAbsent(
                            "415",
                            problem("Unsupported content type")
                    );

                    responses.putIfAbsent(
                            "429",
                            problem("Rate limit exceeded; see Retry-After")
                    );

                } else if (unsafe) {

                    responses.putIfAbsent(
                            "401",
                            problem("Authentication required")
                    );

                    responses.putIfAbsent(
                            "403",
                            problem("Role denied or CSRF token missing/invalid")
                    );

                    responses.putIfAbsent(
                            "429",
                            problem("Rate limit exceeded; see Retry-After")
                    );

                    if (
                            operation.getSecurity() == null &&
                            !login
                    ) {

                        operation.addSecurityItem(
                                new SecurityRequirement()
                                        .addList(SESSION)
                                        .addList(CSRF)
                        );
                    }
                }

                if (administratorRead || authenticatedRead) {

                    operation.addSecurityItem(
                            new SecurityRequirement()
                                    .addList(SESSION)
                    );

                    responses.putIfAbsent(
                            "401",
                            problem("Authentication required")
                    );

                    responses.putIfAbsent(
                            "403",
                            problem("Insufficient permissions")
                    );
                }

                if (administratorRead) {

                    String description =
                            operation.getDescription();

                    operation.setDescription(
                            (description == null
                                    ? ""
                                    : description + "\n\n")
                            + "Requires the ADMINISTRATOR role."
                    );
                }

                if (path.contains("{")) {

                    responses.putIfAbsent(
                            "404",
                            problem("Resource not found")
                    );
                }

                if (path.endsWith("/geocode")) {

                    responses.putIfAbsent(
                            "503",
                            problem("Geocoding provider unavailable")
                    );
                }

                operation.setResponses(responses);
            }
        )
    );
}


    private static Operation loginOperation() {
        Schema<?> form = new ObjectSchema()
                .addProperty("username", new StringSchema().example("synthetic-admin"))
                .addProperty("password", new StringSchema().format("password").maxLength(72))
                .required(List.of("username", "password"));
        return new Operation().tags(List.of("Authentication")).operationId("login")
                .summary("Log in with username and password (form-encoded)")
                .description("Requires the CSRF token from GET /api/v1/auth/csrf. Rotates the session and CSRF token.")
                .addParametersItem(csrfParameter())
                .requestBody(new RequestBody().required(true).content(new Content()
                        .addMediaType("application/x-www-form-urlencoded", new MediaType().schema(form))))
                .responses(new ApiResponses()
                        .addApiResponse("200", new ApiResponse().description("Authenticated profile").content(new Content()
                                .addMediaType("application/json", new MediaType().schema(new ObjectSchema()
                                        .addProperty("username", new StringSchema())
                                        .addProperty("roles", new ArraySchema().items(new StringSchema()))))))
                        .addApiResponse("400", problem("Missing, duplicate or unexpected form fields"))
                        .addApiResponse("401", problem("Invalid credentials (identical for unknown/disabled users)"))
                        .addApiResponse("403", problem("Missing or invalid CSRF token"))
                        .addApiResponse("415", problem("Not form-encoded"))
                        .addApiResponse("429", problem("Too many login attempts; see Retry-After")));
    }

    private static Parameter csrfParameter() {
        return new Parameter().in("header").name("X-CSRF-TOKEN").required(true).schema(new StringSchema())
                .description("Token from GET /api/v1/auth/csrf for the same session");
    }

    private static ApiResponse problem(String description) {
        return new ApiResponse().description(description).content(new Content()
                .addMediaType(PROBLEM_JSON, new MediaType().schema(new Schema<>().$ref(PROBLEM))));
    }


private static Schema<?> problemSchema() {

    return new ObjectSchema()
            .description(
                "RFC 9457 ProblemDetail used for error responses"
            )
            .addProperty(
                "type",
                new StringSchema()
                    .example("about:blank")
            )
            .addProperty(
                "title",
                new StringSchema()
                    .description("HTTP error title")
            )
            .addProperty(
                "status",
                new IntegerSchema()
                    .description("HTTP response status code")
            )
            .addProperty(
                "detail",
                new StringSchema()
                    .description("Explanation of the error")
            )
            .addProperty(
                "instance",
                new StringSchema()
                    .description("Request path")
            )
            .addProperty(
                "requestId",
                new StringSchema()
                    .description("Request correlation identifier")
            )
            .addProperty(
                "errors",
                new ArraySchema()
                    .items(
                        new Schema<>()
                            .$ref("#/components/schemas/ValidationError")
                    )
                    .description(
                        "Present only for validation failures"
                    )
            )
            .required(
                List.of("type", "title", "status")
            );
}}
