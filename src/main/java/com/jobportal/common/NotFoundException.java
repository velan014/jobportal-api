package com.jobportal.common;

/**
 * Exception thrown when a requested resource does not exist or is not visible to the caller (HTTP 404).
 */
public class NotFoundException extends RuntimeException {

    public NotFoundException(String message) {
        super(message);
    }
}
