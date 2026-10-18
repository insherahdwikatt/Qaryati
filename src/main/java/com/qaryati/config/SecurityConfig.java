package com.qaryati.config;

import com.qaryati.user.CurrentUserResponse;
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
import tools.jackson.databind.ObjectMapper;

@Configuration
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, UserDetailsService users,
            PasswordEncoder encoder, ObjectMapper mapper) {
        SecurityProblemSupport problems = new SecurityProblemSupport(mapper);
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(users);
        provider.setPasswordEncoder(encoder);
        http.authenticationProvider(provider);
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/v1/governorates", "/api/v1/villages", "/api/v1/auth/csrf").permitAll()
                .anyRequest().authenticated()
        );
        http.exceptionHandling(errors -> errors
                .authenticationEntryPoint((request, response, exception) -> problems.write(request, response,
                        HttpStatus.UNAUTHORIZED, "Authentication is required."))
                .accessDeniedHandler((request, response, exception) -> problems.write(request, response,
                        HttpStatus.FORBIDDEN, "Access denied or CSRF token missing or invalid.")));
        http.formLogin(login -> login
                .loginPage("/api/v1/auth/login")
                .loginProcessingUrl("/api/v1/auth/login")
                .successHandler((request, response, authentication) -> {
                    response.setStatus(200);
                    response.setContentType("application/json");
                    mapper.writeValue(response.getOutputStream(), CurrentUserResponse.from(authentication));
                })
                .failureHandler((request, response, exception) -> problems.write(request, response,
                        HttpStatus.UNAUTHORIZED, "Invalid credentials."))
                .permitAll());
        http.logout(logout -> logout.logoutUrl("/api/v1/auth/logout")
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));
        // CSRF runs before this filter. Spring's form login retains context persistence,
        // credential erasure, CSRF rotation and session-fixation protection.
        http.addFilterBefore(new LoginValidationFilter(problems), UsernamePasswordAuthenticationFilter.class);
        http.requestCache(cache -> cache.disable());
        return http.build();
    }
}
