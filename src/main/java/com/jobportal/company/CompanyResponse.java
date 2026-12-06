package com.jobportal.company;

import java.time.Instant;

/**
 * Response DTO representing a recruiter's company profile without exposing user data.
 */
public record CompanyResponse(
        Long id,
        String name,
        String website,
        String description,
        String location,
        Instant createdAt
) {

    public static CompanyResponse from(Company company) {
        return new CompanyResponse(
                company.getId(),
                company.getName(),
                company.getWebsite(),
                company.getDescription(),
                company.getLocation(),
                company.getCreatedAt()
        );
    }
}
