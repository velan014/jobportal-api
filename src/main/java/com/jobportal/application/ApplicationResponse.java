package com.jobportal.application;

import com.jobportal.job.Job;

import java.time.Instant;

/**
 * Response DTO returned when a student submits a job application.
 */
public record ApplicationResponse(
        Long applicationId,
        ApplicationStatus status,
        Instant appliedAt,
        String coverNote,
        String resumeUrl,
        JobSummary job
) {

    /**
     * Minimal job details embedded in {@link ApplicationResponse}.
     */
    public record JobSummary(
            Long id,
            String title,
            String companyName
    ) {
        public static JobSummary from(Job job) {
            return new JobSummary(
                    job.getId(),
                    job.getTitle(),
                    job.getCompany().getName()
            );
        }
    }

    public static ApplicationResponse from(Application application) {
        return new ApplicationResponse(
                application.getId(),
                application.getStatus(),
                application.getAppliedAt(),
                application.getCoverNote(),
                application.getResumeUrl(),
                JobSummary.from(application.getJob())
        );
    }
}
