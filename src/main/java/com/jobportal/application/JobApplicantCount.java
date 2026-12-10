package com.jobportal.application;

/**
 * Projection record holding total application counts per job ID.
 */
public record JobApplicantCount(Long jobId, long count) {
}
