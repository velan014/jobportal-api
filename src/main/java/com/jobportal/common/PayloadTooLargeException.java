package com.jobportal.common;

/**
 * Exception thrown when an uploaded file exceeds the allowed size limit (HTTP 413).
 */
public class PayloadTooLargeException extends RuntimeException {

    public PayloadTooLargeException(String message) {
        super(message);
    }
}
