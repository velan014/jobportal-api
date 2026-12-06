package com.jobportal.admin;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for approving or rejecting a pending job posting.
 */
public record ApprovalRequest(
        @NotNull(message = "must not be null")
        ApprovalDecision decision,

        @Size(max = 500, message = "must be at most 500 characters")
        String reason
) {

    public ApprovalRequest {
        reason = normalizeOptional(reason);
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
