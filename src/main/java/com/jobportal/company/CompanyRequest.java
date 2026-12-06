package com.jobportal.company;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request DTO for creating or updating the authenticated recruiter's company profile.
 */
public record CompanyRequest(
        @NotBlank(message = "must not be blank")
        @Size(min = 2, max = 150, message = "must be between 2 and 150 characters")
        String name,

        @Size(max = 255, message = "must be at most 255 characters")
        @Pattern(regexp = "^https?://\\S+$", message = "must be a valid http or https URL")
        String website,

        @Size(max = 5000, message = "must be at most 5000 characters")
        String description,

        @Size(max = 150, message = "must be at most 150 characters")
        String location
) {

    public CompanyRequest {
        name = name == null ? null : name.trim();
        website = normalizeOptional(website);
        description = normalizeOptional(description);
        location = normalizeOptional(location);
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
