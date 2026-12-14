package com.taskflow.common.exception;

import org.springframework.http.HttpStatus;

/**
 * Base class for all expected (business) errors. Carrying the HTTP status
 * lets the global handler translate exceptions without a switch statement.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
