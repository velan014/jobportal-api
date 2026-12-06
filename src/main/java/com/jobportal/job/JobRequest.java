package com.jobportal.job;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Request DTO for creating or updating a job posting.
 */
public record JobRequest(
        @NotBlank(message = "must not be blank")
        @Size(min = 3, max = 150, message = "must be between 3 and 150 characters")
        String title,

        @NotBlank(message = "must not be blank")
        @Size(min = 10, max = 10000, message = "must be between 10 and 10000 characters")
        String description,

        @Size(max = 150, message = "must be at most 150 characters")
        String location,

        @NotNull(message = "must not be null")
        JobType jobType,

        @NotNull(message = "must not be null")
        ExperienceLevel experienceLevel,

        @DecimalMin(value = "0.00", inclusive = true, message = "must be 0 or greater")
        @Digits(integer = 10, fraction = 2, message = "must have at most 10 integer digits and 2 decimals")
        BigDecimal salaryMin,

        @DecimalMin(value = "0.00", inclusive = true, message = "must be 0 or greater")
        @Digits(integer = 10, fraction = 2, message = "must have at most 10 integer digits and 2 decimals")
        BigDecimal salaryMax,

        LocalDate deadline
) {

    public JobRequest {
        title = title == null ? null : title.trim();
        description = description == null ? null : description.trim();
        location = normalizeOptional(location);
    }

    @AssertTrue(message = "salaryMax must be greater than or equal to salaryMin")
    public boolean isSalaryRangeValid() {
        if (salaryMin == null || salaryMax == null) {
            return true;
        }
        return salaryMax.compareTo(salaryMin) >= 0;
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
