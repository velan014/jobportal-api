package com.jobportal.common;

/**
 * Exception thrown when a required external integration is not configured (HTTP 503).
 */
public class ServiceUnavailableException extends RuntimeException {

    public ServiceUnavailableException(String message) {
        super(message);
    }
}
