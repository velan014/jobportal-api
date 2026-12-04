package com.jobportal.user;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for updating the authenticated user's profile.
 */
public record UpdateProfileRequest(
        @NotBlank(message = "must not be blank")
        @Size(min = 2, max = 100, message = "must be between 2 and 100 characters")
        String name,

        @Size(max = 500, message = "must be at most 500 characters")
        @Pattern(regexp = "^https://\\S+$", message = "must be a valid https URL")
        String resumeUrl
) {
}
