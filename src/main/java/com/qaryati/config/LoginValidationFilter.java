package com.qaryati.config;

import com.qaryati.user.PasswordInput;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.web.filter.OncePerRequestFilter;

/** Validates the actual form consumed by Spring's authentication filter; no entity binding. */
final class LoginValidationFilter extends OncePerRequestFilter {
    private final SecurityProblemSupport problems;
    LoginValidationFilter(SecurityProblemSupport problems) { this.problems = problems; }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod())
                || !"/api/v1/auth/login".equals(request.getRequestURI().substring(request.getContextPath().length()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!isForm(request.getContentType())) {
            response.setHeader("Accept", MediaType.APPLICATION_FORM_URLENCODED_VALUE);
            problems.write(request, response, HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                    "Login requires application/x-www-form-urlencoded.");
            return;
        }
        List<ApiExceptionHandler.ValidationError> errors = new ArrayList<>();
        if (request.getQueryString() != null || request.getParameterMap().keySet().stream()
                .anyMatch(name -> !Set.of("username", "password", "_csrf").contains(name))) {
            errors.add(new ApiExceptionHandler.ValidationError("request", "Unexpected login parameters."));
        }
        String username = request.getParameter("username");
        if (username == null || username.isBlank() || !single(request, "username")) {
            errors.add(new ApiExceptionHandler.ValidationError("username", "Provide one nonblank username."));
        }
        if (!PasswordInput.isSupported(request.getParameter("password")) || !single(request, "password")) {
            errors.add(new ApiExceptionHandler.ValidationError("password", "Provide one password of 1 to 72 UTF-8 bytes."));
        }
        if (!errors.isEmpty()) {
            ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Request validation failed.");
            problem.setType(URI.create("about:blank"));
            problem.setInstance(URI.create(request.getRequestURI()));
            problem.setProperty("errors", errors);
            problems.write(request, response, problem);
            return;
        }
        chain.doFilter(request, response);
    }

    private boolean single(HttpServletRequest request, String name) {
        String[] values = request.getParameterValues(name);
        return values != null && values.length == 1;
    }

    private boolean isForm(String contentType) {
        try {
            return contentType != null && MediaType.APPLICATION_FORM_URLENCODED
                    .isCompatibleWith(MediaType.parseMediaType(contentType));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }
}
