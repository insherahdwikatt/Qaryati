package com.qaryati.config;

import com.qaryati.user.CurrentUserResponse;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import java.util.List;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableConfigurationProperties({CorsProperties.class, RateLimitProperties.class})
public class SecurityConfig {

        @Bean
        public PasswordEncoder passwordEncoder() {
                return new BCryptPasswordEncoder(12);
        }

        @Bean
        public SecurityFilterChain securityFilterChain(HttpSecurity http, UserDetailsService users,
                        PasswordEncoder encoder, ObjectMapper mapper, CorsProperties cors,
                        RateLimitProperties rateLimits) {
                SecurityProblemSupport problems = new SecurityProblemSupport(mapper);
                DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
                provider.setPasswordEncoder(encoder);
                http.authenticationProvider(provider);
                http.authorizeHttpRequests(auth -> auth
                                // Allow the container to render errors, without opening /error to direct
                                // requests.
                                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                                .requestMatchers(HttpMethod.GET, "/api/v1/villages/{villageId}/population-records",
                                                "/api/v1/villages/{villageId}/population-records/{recordId}",
                                                "/api/v1/villages/{villageId}/population-records/{recordId}/conflicts")
                                .permitAll()
                                .requestMatchers(HttpMethod.GET, "/api/v1/source-references")
                                .hasAnyRole("CONTRIBUTOR", "VERIFIER", "ADMINISTRATOR")
                                .requestMatchers(HttpMethod.POST, "/api/v1/villages/{villageId}/population-records",
                                                "/api/v1/villages/{villageId}/population-records/{recordId}/corrections")
                                .hasAnyRole("CONTRIBUTOR", "ADMINISTRATOR")
                                .requestMatchers(HttpMethod.PUT,
                                                "/api/v1/villages/{villageId}/population-records/{recordId}")
                                .hasAnyRole("CONTRIBUTOR", "ADMINISTRATOR")
                                .requestMatchers(HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/population-records/{recordId}/review")
                                .hasAnyRole("VERIFIER", "ADMINISTRATOR")
                                .requestMatchers(HttpMethod.GET, "/api/v1/governorates", "/api/v1/villages",
                                                "/api/v1/auth/csrf")
                                .permitAll()
                                .requestMatchers(HttpMethod.GET, "/api/v1/villages/search", "/api/v1/villages/suggest",
                                                "/api/v1/villages/compare",
                                                "/api/v1/villages/{id}", "/api/v1/population-summaries/governorates")
                                .permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/v1/governorates").hasRole("ADMINISTRATOR")
                                .requestMatchers(HttpMethod.POST, "/api/v1/villages").hasRole("ADMINISTRATOR")
                                .requestMatchers(HttpMethod.PUT, "/api/v1/villages/{id}").hasRole("ADMINISTRATOR")
                                .requestMatchers(HttpMethod.DELETE, "/api/v1/villages/{id}").hasRole("ADMINISTRATOR")
                                .requestMatchers(HttpMethod.GET, "/api/v1/sources", "/api/v1/sources/{id}",
                                                "/api/v1/villages/{villageId}/sources", "/api/v1/audit-logs")
                                .hasRole("ADMINISTRATOR")
                                .requestMatchers(HttpMethod.POST, "/api/v1/sources").hasRole("ADMINISTRATOR")
                                .requestMatchers(HttpMethod.PUT, "/api/v1/sources/{id}",
                                                "/api/v1/villages/{villageId}/sources/{sourceId}")
                                .hasRole("ADMINISTRATOR")
                                .requestMatchers(HttpMethod.DELETE, "/api/v1/sources/{id}",
                                                "/api/v1/villages/{villageId}/sources/{sourceId}")
                                .hasRole("ADMINISTRATOR")
                                .requestMatchers(HttpMethod.GET, "/api/v1/auth/me", "/actuator/health",
                                                "/actuator/info")
                                .authenticated()
                                // New routes need an explicit policy; even ADMINISTRATOR has no implicit
                                // bypass.
                                .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/villages/{villageId}/names")
                                .permitAll()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/names")
                                .hasRole("ADMINISTRATOR")

                                .requestMatchers(
                                                HttpMethod.PUT,
                                                "/api/v1/villages/{villageId}/names/{id}")
                                .hasRole("ADMINISTRATOR")

                                .requestMatchers(
                                                HttpMethod.DELETE,
                                                "/api/v1/villages/{villageId}/names/{id}")
                                .hasRole("ADMINISTRATOR")
                                .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/villages/{villageId}/neighbors")
                                .permitAll()

                                .requestMatchers(
                                                HttpMethod.PUT,
                                                "/api/v1/villages/{villageId}/neighbors/{neighborVillageId}")
                                .hasRole("ADMINISTRATOR")

                                .requestMatchers(
                                                HttpMethod.DELETE,
                                                "/api/v1/villages/{villageId}/neighbors/{neighborVillageId}")
                                .hasRole("ADMINISTRATOR")
                                .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/villages/{villageId}/history-entries",
                                                "/api/v1/villages/{villageId}/history-entries/{id}")
                                .permitAll()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/history-entries")
                                .authenticated()

                                .requestMatchers(
                                                HttpMethod.PUT,
                                                "/api/v1/villages/{villageId}/history-entries/{id}")
                                .authenticated()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/history-entries/{id}/review")
                                .hasRole("ADMINISTRATOR")
                                .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/villages/{villageId}/heritage-items",
                                                "/api/v1/villages/{villageId}/heritage-items/{id}")
                                .permitAll()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/heritage-items")
                                .authenticated()

                                .requestMatchers(
                                                HttpMethod.PUT,
                                                "/api/v1/villages/{villageId}/heritage-items/{id}")
                                .authenticated()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/heritage-items/{id}/review")
                                .hasRole("ADMINISTRATOR").requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/villages/{villageId}/heritage-items",
                                                "/api/v1/villages/{villageId}/heritage-items/{id}")
                                .permitAll()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/heritage-items")
                                .authenticated()

                                .requestMatchers(
                                                HttpMethod.PUT,
                                                "/api/v1/villages/{villageId}/heritage-items/{id}")
                                .authenticated()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/heritage-items/{id}/review")
                                .hasRole("ADMINISTRATOR")
                                .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/villages/{villageId}/economic-activities",
                                                "/api/v1/villages/{villageId}/economic-activities/{id}")
                                .permitAll()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/economic-activities")
                                .authenticated()

                                .requestMatchers(
                                                HttpMethod.PUT,
                                                "/api/v1/villages/{villageId}/economic-activities/{id}")
                                .authenticated()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/economic-activities/{id}/review")
                                .hasRole("ADMINISTRATOR")
                                .requestMatchers(
                                                HttpMethod.GET,
                                                "/api/v1/villages/{villageId}/facilities",
                                                "/api/v1/villages/{villageId}/facilities/{id}")
                                .permitAll()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/facilities")
                                .authenticated()

                                .requestMatchers(
                                                HttpMethod.PUT,
                                                "/api/v1/villages/{villageId}/facilities/{id}")
                                .authenticated()

                                .requestMatchers(
                                                HttpMethod.POST,
                                                "/api/v1/villages/{villageId}/facilities/{id}/review")
                                .hasRole("ADMINISTRATOR")
                                // OpenAPI description and Swagger UI (disabled in prod unless configured).
                                .requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**",
                                                "/swagger-ui.html", "/swagger-ui/**")
                                .permitAll()
                                // External geocoding: administrator-only, it consumes a rate-limited provider.
                                .requestMatchers(HttpMethod.GET, "/api/v1/villages/{villageId}/geocode")
                                .hasRole("ADMINISTRATOR")
                                .requestMatchers(HttpMethod.POST, "/api/v1/villages/{villageId}/geocode/apply")
                                .hasRole("ADMINISTRATOR")
                                .requestMatchers(
        HttpMethod.POST,
        "/api/v1/auth/register"
).permitAll()
.requestMatchers(
        HttpMethod.GET,
        "/api/v1/villages/{villageId}/data-quality",
        "/api/v1/villages/{villageId}/recommendations",
        "/api/v1/villages/{villageId}/timeline",
        "/api/v1/villages/{villageId}/neighbors/suggestions"
)
.permitAll()
.requestMatchers(
        HttpMethod.GET,
        "/api/v1/admin/data-quality/report"
)
.hasRole("ADMINISTRATOR")
.anyRequest().denyAll());
                http.exceptionHandling(errors -> errors
                                .authenticationEntryPoint(
                                                (request, response, exception) -> problems.write(request, response,
                                                                HttpStatus.UNAUTHORIZED, "Authentication is required."))
                                .accessDeniedHandler((request, response, exception) -> problems.write(request, response,
                                                HttpStatus.FORBIDDEN,
                                                "Access denied or CSRF token missing or invalid.")));
                http.formLogin(login -> login
                                .loginPage("/api/v1/auth/login")
                                .loginProcessingUrl("/api/v1/auth/login")
                                .successHandler((request, response, authentication) -> {
                                        response.setStatus(200);
                                        response.setContentType("application/json");
                                        mapper.writeValue(response.getOutputStream(),
                                                        CurrentUserResponse.from(authentication));
                                })
                                .failureHandler((request, response, exception) -> problems.write(request, response,
                                                HttpStatus.UNAUTHORIZED, "Invalid credentials.")));
                http.logout(logout -> logout.logoutUrl("/api/v1/auth/logout")
                                .deleteCookies("JSESSIONID")
                                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));
                // CSRF runs before this filter. Spring's form login retains context
                // persistence,
                // credential erasure, CSRF rotation and session-fixation protection.
                http.addFilterBefore(new LoginValidationFilter(problems), UsernamePasswordAuthenticationFilter.class);
                http.cors(c -> c.configurationSource(corsConfigurationSource(cors)));
                // Rate limiting runs before CSRF and authentication, so throttled clients cost no BCrypt work.
                http.addFilterAfter(new RateLimitFilter(rateLimits, problems, System::nanoTime),
                                SecurityContextHolderFilter.class);
                http.requestCache(cache -> cache.disable());
                return http.build();
        }

        /**
         * Exact-origin, credentialed CORS for the session cookie. With no configured origins no
         * CORS headers are produced, so browsers keep enforcing the same-origin policy.
         */
        static CorsConfigurationSource corsConfigurationSource(CorsProperties cors) {
                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
                if (cors.allowedOrigins().isEmpty()) {
                        return source;
                }
                CorsConfiguration configuration = new CorsConfiguration();
                configuration.setAllowedOrigins(cors.allowedOrigins());
                configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
                configuration.setAllowedHeaders(List.of("Content-Type", "Accept", "X-CSRF-TOKEN",
                                RequestCorrelationFilter.HEADER));
                configuration.setExposedHeaders(List.of(RequestCorrelationFilter.HEADER, "Location", "Retry-After"));
                configuration.setAllowCredentials(true);
                configuration.setMaxAge(cors.maxAge());
                source.registerCorsConfiguration("/api/**", configuration);
                return source;
        }
}
