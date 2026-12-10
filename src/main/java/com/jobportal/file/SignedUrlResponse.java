package com.jobportal.file;

/**
 * Response DTO containing a short-lived signed download URL for a resume PDF.
 */
public record SignedUrlResponse(
        String signedUrl,
        int expiresIn
) {
}
