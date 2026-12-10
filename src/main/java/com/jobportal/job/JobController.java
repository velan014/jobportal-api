package com.jobportal.job;

import com.jobportal.common.PageResponse;
import com.jobportal.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller for public job search, job details, and recruiter job CRUD.
 */
@RestController
@RequestMapping("/api")
public class JobController {

    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @GetMapping("/jobs")
    public PageResponse<JobResponse> searchPublicJobs(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) JobType jobType,
            @RequestParam(required = false) ExperienceLevel experienceLevel,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "createdAt,desc") String sort) {
        return jobService.searchPublicJobs(keyword, location, jobType, experienceLevel, page, size, sort);
    }

    @GetMapping("/jobs/{id}")
    public JobResponse getJobById(
            @PathVariable Long id,
            @AuthenticationPrincipal UserPrincipal principal) {
        return jobService.getJobById(id, principal);
    }

    @PostMapping("/jobs")
    @PreAuthorize("hasRole('RECRUITER')")
    public ResponseEntity<JobResponse> createJob(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody JobRequest request) {
        JobResponse created = jobService.createJob(principal.getId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/jobs/{id}")
    @PreAuthorize("hasRole('RECRUITER')")
    public JobResponse updateJob(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody JobRequest request) {
        return jobService.updateJob(principal.getId(), id, request);
    }

    @DeleteMapping("/jobs/{id}")
    @PreAuthorize("hasRole('RECRUITER')")
    public ResponseEntity<Void> closeJob(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id) {
        jobService.closeJob(principal.getId(), id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/recruiter/jobs")
    @PreAuthorize("hasRole('RECRUITER')")
    public PageResponse<RecruiterJobResponse> getRecruiterJobs(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestParam(required = false) JobStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return jobService.getRecruiterJobs(principal.getId(), status, page, size);
    }
}
