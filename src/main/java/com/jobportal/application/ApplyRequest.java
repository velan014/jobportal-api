package com.jobportal.application;

import jakarta.validation.constraints.Size;

/**
 * Request DTO for submitting a student job application.
 */
public record ApplyRequest(
        @Size(max = 500, message = "must be at most 500 characters")
        String resumeUrl,

        @Size(max = 2000, message = "must be at most 2000 characters")
        String coverNote
) {

    public ApplyRequest {
        resumeUrl = normalizeOptional(resumeUrl);
        coverNote = normalizeOptional(coverNote);
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
