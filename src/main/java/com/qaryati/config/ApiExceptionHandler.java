package com.qaryati.config;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import com.qaryati.shared.ResourceNotFoundException;
import com.qaryati.shared.DataConflictException;
import com.qaryati.shared.ServiceUnavailableException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Shared HTTP infrastructure; domain modules retain ownership of business rules. */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    public record ValidationError(String field, String message) {}

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ProblemDetail problem = problem(status, request);
        if (ex instanceof DataConflictException conflict) problem.setDetail(conflict.getMessage());
        if (ex instanceof ServiceUnavailableException unavailable) problem.setDetail(unavailable.getMessage());
        if (ex instanceof MethodArgumentNotValidException validation) {
            List<ValidationError> errors = new ArrayList<>();
            validation.getBindingResult().getFieldErrors().forEach(error ->
                    errors.add(new ValidationError(error.getField(), validationMessage(error.getCode()))));
            validation.getBindingResult().getGlobalErrors().forEach(error ->
                    errors.add(new ValidationError("request", "Invalid value.")));
            problem.setProperty("errors", errors);
            problem.setDetail("Request validation failed.");
        } else if (ex instanceof HandlerMethodValidationException validation
                && !validation.isForReturnValue()) {
            List<ValidationError> errors = new ArrayList<>();
            validation.getParameterValidationResults().forEach(result -> {
                String name = result.getMethodParameter().getParameterName();
                result.getResolvableErrors().forEach(error -> errors.add(new ValidationError(
                        name == null ? "parameter" : name, validationMessage(
                                error.getCodes() == null || error.getCodes().length == 0
                                        ? null : error.getCodes()[error.getCodes().length - 1]))));
            });
            validation.getCrossParameterValidationResults().forEach(error ->
                    errors.add(new ValidationError("request", "Invalid value.")));
            problem.setProperty("errors", errors);
            problem.setDetail("Request validation failed.");
        }
        if (ex instanceof ServiceUnavailableException) {
            // Expected dependency outage, already logged by the integration without provider details.
            log.warn("External dependency unavailable: {}", ex.getMessage());
        } else if (status.is5xxServerError()) {
            log.error("Unhandled server failure", ex);
        }
        // Keep Spring's protocol headers (Allow, Accept, etc.) and committed-response handling.
        return super.handleExceptionInternal(ex, problem, headers, status, request);
    }

    private String validationMessage(String code) {
        // Do not interpolate rejected values or expose custom validator implementation details.
        if (code == null) return "Invalid value.";
        return switch (code) {
            case "NotBlank" -> "Must not be blank.";
            case "NotNull" -> "Must be provided.";
            case "NotEmpty" -> "Must not be empty.";
            case "Min", "DecimalMin", "Positive", "PositiveOrZero" -> "Below the permitted minimum.";
            case "Max", "DecimalMax", "Negative", "NegativeOrZero" -> "Above the permitted maximum.";
            case "Size" -> "Size is outside the permitted range.";
            case "Email", "Pattern" -> "Invalid format.";
            default -> "Invalid value.";
        };
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Object> handleUnexpected(Exception ex, WebRequest request) {
        // Let Spring Security keep control of authorization failures.
        if (ex instanceof AccessDeniedException denied) {
            throw denied;
        }
        return handleExceptionInternal(ex, null, new HttpHeaders(),
                HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<Object> handleMissingResource(ResourceNotFoundException ex, WebRequest request) {
        return handleExceptionInternal(ex, null, new HttpHeaders(), HttpStatus.NOT_FOUND, request);
    }

    @ExceptionHandler(ServiceUnavailableException.class)
    public ResponseEntity<Object> handleUnavailable(ServiceUnavailableException ex, WebRequest request) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RETRY_AFTER, "30");
        return handleExceptionInternal(ex, null, headers, HttpStatus.SERVICE_UNAVAILABLE, request);
    }

    @ExceptionHandler(DataConflictException.class)
    public ResponseEntity<Object> handleDataConflict(DataConflictException ex, WebRequest request) {
        return handleExceptionInternal(ex, null, new HttpHeaders(), HttpStatus.CONFLICT, request);
    }

    private ProblemDetail problem(HttpStatusCode status, WebRequest request) {
        String detail = switch (status.value()) {
            case 400 -> "The request is invalid. Check its body and parameters.";
            case 404 -> "The requested resource was not found.";
            case 405 -> "The HTTP method is not supported for this resource.";
            case 406 -> "The requested response media type is not supported.";
            case 409 -> "The request conflicts with existing data.";
            case 413 -> "The request is too large.";
            case 415 -> "The request media type is not supported.";
            default -> status.is5xxServerError()
                    ? "An unexpected server error occurred."
                    : "The request could not be completed.";
        };
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create("about:blank"));
        if (request instanceof ServletWebRequest servletRequest) {
            // Exclude query values, which can contain sensitive input.
            problem.setInstance(URI.create(servletRequest.getRequest().getRequestURI()));
        }
        String requestId = RequestCorrelationFilter.current();
        if (requestId != null) problem.setProperty("requestId", requestId);
        return problem;
    }
}
