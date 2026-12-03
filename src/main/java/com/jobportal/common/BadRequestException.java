package com.jobportal.common;

/**
 * Exception thrown when the client sends an invalid request or violates input constraints (HTTP 400).
 */
public class BadRequestException extends RuntimeException {

    public BadRequestException(String message) {
        super(message);
    }
}
