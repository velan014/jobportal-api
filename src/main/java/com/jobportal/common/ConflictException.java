package com.jobportal.common;

/**
 * Exception thrown when an operation conflicts with existing state, such as duplicates or invalid transitions (HTTP 409).
 */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
