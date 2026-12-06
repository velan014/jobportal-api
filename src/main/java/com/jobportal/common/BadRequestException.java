package com.jobportal.common;

import java.util.List;

/**
 * Exception thrown when the client sends an invalid request or violates input constraints (HTTP 400).
 */
public class BadRequestException extends RuntimeException {

    private final List<ApiError.FieldError> fieldErrors;

    public BadRequestException(String message) {
        super(message);
        this.fieldErrors = null;
    }

    public BadRequestException(String message, List<ApiError.FieldError> fieldErrors) {
        super(message);
        this.fieldErrors = fieldErrors;
    }

    public List<ApiError.FieldError> getFieldErrors() {
        return fieldErrors;
    }
}
