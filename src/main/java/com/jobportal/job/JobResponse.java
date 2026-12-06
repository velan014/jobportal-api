package com.jobportal.job;

import com.jobportal.company.Company;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/**
 * Response DTO representing a job posting with a minimal company summary.
 */
public record JobResponse(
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
        CompanySummary company
) {

    /**
     * Minimal company summary embedded in {@link JobResponse}.
     */
    public record CompanySummary(
            Long id,
            String name,
            String location
    ) {
        public static CompanySummary from(Company company) {
            return new CompanySummary(
                    company.getId(),
                    company.getName(),
                    company.getLocation()
            );
        }
    }

    public static JobResponse from(Job job) {
        return new JobResponse(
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
                CompanySummary.from(job.getCompany())
        );
    }
}
