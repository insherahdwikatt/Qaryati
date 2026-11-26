package com.qaryati.shared;

/**
 * A required external dependency is temporarily unavailable. Mapped to 503 ProblemDetail.
 * The message must be a constant, client-safe description (never provider error bodies).
 */
public class ServiceUnavailableException extends RuntimeException {
    public ServiceUnavailableException(String safeDetail) {
        super(safeDetail);
    }

    public ServiceUnavailableException(String safeDetail, Throwable cause) {
        super(safeDetail, cause);
    }
}
