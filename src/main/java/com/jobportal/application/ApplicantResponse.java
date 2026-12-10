package com.jobportal.application;

import com.jobportal.user.User;

import java.time.Instant;

/**
 * Response DTO representing a job applicant for owning recruiters without exposing sensitive user fields.
 */
public record ApplicantResponse(
        Long applicationId,
        ApplicationStatus status,
        Instant appliedAt,
        String coverNote,
        String resumeUrl,
        StudentSummary student
) {

    /**
     * Minimal student identity embedded in {@link ApplicantResponse}.
     */
    public record StudentSummary(
            Long id,
            String name,
            String email
    ) {
        public static StudentSummary from(User student) {
            return new StudentSummary(
                    student.getId(),
                    student.getName(),
                    student.getEmail()
            );
        }
    }

    public static ApplicantResponse from(Application application) {
        return new ApplicantResponse(
                application.getId(),
                application.getStatus(),
                application.getAppliedAt(),
                application.getCoverNote(),
                application.getResumeUrl(),
                StudentSummary.from(application.getStudent())
        );
    }
}
