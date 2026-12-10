package com.jobportal.common;

/**
 * Exception thrown when an upstream dependency such as object storage fails (HTTP 502).
 */
public class BadGatewayException extends RuntimeException {

    public BadGatewayException(String message) {
        super(message);
    }
}
