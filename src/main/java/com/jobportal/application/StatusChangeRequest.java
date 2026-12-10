package com.jobportal.application;

import jakarta.validation.constraints.NotNull;

/**
 * Request DTO for updating an application's status.
 */
public record StatusChangeRequest(
        @NotNull(message = "must not be null")
        ApplicationStatus status
) {
}
