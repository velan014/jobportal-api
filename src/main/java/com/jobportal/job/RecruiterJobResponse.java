package com.jobportal.job;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Response DTO returned for recruiter job listings, including total applicant count.
 */
public record RecruiterJobResponse(
        Long id,
        String title,
        String description,
        String location,
        JobType jobType,
        ExperienceLevel experienceLevel,
        BigDecimal salaryMin,
        BigDecimal salaryMax,
        LocalDate deadline,
        JobStatus status,
        String rejectionReason,
        Instant createdAt,
        JobResponse.CompanySummary company,
        long applicantCount
) {

    public static RecruiterJobResponse from(Job job, long applicantCount) {
        return new RecruiterJobResponse(
                job.getId(),
                job.getTitle(),
                job.getDescription(),
                job.getLocation(),
                job.getJobType(),
                job.getExperienceLevel(),
                job.getSalaryMin(),
                job.getSalaryMax(),
                job.getDeadline(),
                job.getStatus(),
                job.getRejectionReason(),
                job.getCreatedAt(),
                JobResponse.CompanySummary.from(job.getCompany()),
                applicantCount
        );
    }
}
