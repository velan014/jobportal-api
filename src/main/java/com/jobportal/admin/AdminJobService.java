package com.jobportal.admin;

import com.jobportal.common.ApiError;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.ConflictException;
import com.jobportal.common.NotFoundException;
import com.jobportal.common.PageResponse;
import com.jobportal.job.Job;
import com.jobportal.job.JobRepository;
import com.jobportal.job.JobResponse;
import com.jobportal.job.JobStatus;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * Service handling administrator job listing and approval or rejection decisions.
 */
@Slf4j
@Service
public class AdminJobService {

    private static final int MAX_PAGE_SIZE = 50;

    private final JobRepository jobRepository;
    private final Clock clock;

    public AdminJobService(JobRepository jobRepository, Clock clock) {
        this.jobRepository = jobRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<JobResponse> listJobs(JobStatus status, int page, int size) {
        if (page < 0) {
            throw new BadRequestException("page must be 0 or greater");
        }
        if (size < 1) {
            throw new BadRequestException("size must be 1 or greater");
        }

        int effectiveSize = Math.min(size, MAX_PAGE_SIZE);
        JobStatus targetStatus = status != null ? status : JobStatus.PENDING;
        Sort sort = targetStatus == JobStatus.PENDING
                ? Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"))
                : Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

        Pageable pageable = PageRequest.of(page, effectiveSize, sort);
        Page<JobResponse> jobs = jobRepository.findByStatus(targetStatus, pageable).map(JobResponse::from);
        return PageResponse.from(jobs);
    }

    @Transactional
    public JobResponse reviewJob(Long adminId, Long jobId, ApprovalRequest request) {
        Job job = jobRepository.findWithCompanyById(jobId)
                .orElseThrow(() -> new NotFoundException("Job not found"));

        if (request.decision() == ApprovalDecision.REJECT && request.reason() == null) {
            throw new BadRequestException(
                    "Validation failed",
                    List.of(new ApiError.FieldError("reason", "must not be blank when rejecting a job"))
            );
        }

        if (job.getStatus() != JobStatus.PENDING) {
            throw new ConflictException("Only PENDING jobs can be approved or rejected");
        }

        if (request.decision() == ApprovalDecision.APPROVE
                && job.getDeadline() != null
                && job.getDeadline().isBefore(LocalDate.now(clock))) {
            throw new ConflictException("Cannot approve a job whose deadline has already passed");
        }

        JobStatus newStatus = request.decision() == ApprovalDecision.APPROVE ? JobStatus.OPEN : JobStatus.REJECTED;
        String newReason = request.decision() == ApprovalDecision.APPROVE ? null : request.reason();

        int updated = jobRepository.updateStatusIfCurrent(
                jobId,
                JobStatus.PENDING,
                newStatus,
                newReason,
                Instant.now(clock)
        );

        if (updated == 0) {
            jobRepository.findWithCompanyById(jobId)
                    .orElseThrow(() -> new NotFoundException("Job not found"));
            throw new ConflictException("Job is no longer pending");
        }

        Job reloaded = jobRepository.findWithCompanyById(jobId)
                .orElseThrow(() -> new NotFoundException("Job not found"));

        log.info("Job approval decision recorded: jobId={}, decision={}, adminId={}",
                jobId, request.decision(), adminId);
        return JobResponse.from(reloaded);
    }
}
