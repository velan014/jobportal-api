package com.jobportal.admin;

import com.jobportal.common.PageResponse;
import com.jobportal.job.JobResponse;
import com.jobportal.job.JobStatus;
import com.jobportal.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing administrator endpoints for moderating job postings.
 */
@RestController
@RequestMapping("/api/admin/jobs")
@PreAuthorize("hasRole('ADMIN')")
public class AdminJobController {

    private final AdminJobService adminJobService;

    public AdminJobController(AdminJobService adminJobService) {
        this.adminJobService = adminJobService;
    }

    @GetMapping
    public PageResponse<JobResponse> listJobs(
            @RequestParam(defaultValue = "PENDING") JobStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return adminJobService.listJobs(status, page, size);
    }

    @PatchMapping("/{id}/approval")
    public JobResponse reviewJob(
            @AuthenticationPrincipal UserPrincipal principal,
            @PathVariable Long id,
            @Valid @RequestBody ApprovalRequest request) {
        return adminJobService.reviewJob(principal.getId(), id, request);
    }
}
