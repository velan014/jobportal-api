package com.jobportal.application;

import com.jobportal.job.Job;
import com.jobportal.job.JobStatus;

import java.time.Instant;

/**
 * Response DTO representing a student's own application with job status details.
 */
public record MyApplicationResponse(
        Long applicationId,
        ApplicationStatus status,
        Instant appliedAt,
        String coverNote,
        String resumeUrl,
        JobSummary job
) {

    /**
     * Job summary including current job status for student application history.
     */
    public record JobSummary(
            Long id,
            String title,
            String companyName,
            JobStatus status
    ) {
        public static JobSummary from(Job job) {
            return new JobSummary(
                    job.getId(),
                    job.getTitle(),
                    job.getCompany().getName(),
                    job.getStatus()
            );
        }
    }

    public static MyApplicationResponse from(Application application) {
        return new MyApplicationResponse(
                application.getId(),
                application.getStatus(),
                application.getAppliedAt(),
                application.getCoverNote(),
                application.getResumeUrl(),
                JobSummary.from(application.getJob())
        );
    }
}
