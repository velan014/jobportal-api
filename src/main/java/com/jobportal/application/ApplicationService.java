package com.jobportal.application;

import com.jobportal.common.ApiError;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.ConflictException;
import com.jobportal.common.NotFoundException;
import com.jobportal.common.PageResponse;
import com.jobportal.file.ResumeUrlParser;
import com.jobportal.job.Job;
import com.jobportal.job.JobRepository;
import com.jobportal.job.JobStatus;
import com.jobportal.user.User;
import com.jobportal.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Service handling job application submission, student application history, and recruiter review.
 */
@Service
public class ApplicationService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final Sort DEFAULT_SORT = Sort.by(Sort.Order.desc("appliedAt"), Sort.Order.desc("id"));
    private static final Map<ApplicationStatus, Set<ApplicationStatus>> ALLOWED_TRANSITIONS = Map.of(
            ApplicationStatus.APPLIED, EnumSet.of(ApplicationStatus.SHORTLISTED, ApplicationStatus.REJECTED),
            ApplicationStatus.SHORTLISTED, EnumSet.of(ApplicationStatus.HIRED, ApplicationStatus.REJECTED),
            ApplicationStatus.REJECTED, EnumSet.noneOf(ApplicationStatus.class),
            ApplicationStatus.HIRED, EnumSet.noneOf(ApplicationStatus.class)
    );

    private final ApplicationRepository applicationRepository;
    private final JobRepository jobRepository;
    private final UserRepository userRepository;
    private final ResumeUrlParser resumeUrlParser;
    private final Clock clock;

    public ApplicationService(
            ApplicationRepository applicationRepository,
            JobRepository jobRepository,
            UserRepository userRepository,
            ResumeUrlParser resumeUrlParser,
            Clock clock) {
        this.applicationRepository = applicationRepository;
        this.jobRepository = jobRepository;
        this.userRepository = userRepository;
        this.resumeUrlParser = resumeUrlParser;
        this.clock = clock;
    }

    @Transactional
    public ApplicationResponse applyToJob(Long studentId, Long jobId, ApplyRequest request) {
        ApplyRequest effectiveRequest = request != null ? request : new ApplyRequest(null, null);
        Job job = jobRepository.findByIdWithCompany(jobId)
                .orElseThrow(() -> new NotFoundException("Job not found"));

        if (job.getStatus() == JobStatus.PENDING || job.getStatus() == JobStatus.REJECTED) {
            throw new NotFoundException("Job not found");
        }
        if (job.getStatus() != JobStatus.OPEN
                || (job.getDeadline() != null && job.getDeadline().isBefore(LocalDate.now(clock)))) {
            throw new BadRequestException("This job is not accepting applications");
        }

        User student = userRepository.findById(studentId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        String resolvedResumeUrl = resolveResumeUrl(studentId, student, effectiveRequest.resumeUrl());

        if (applicationRepository.existsByJobIdAndStudentId(jobId, studentId)) {
            throw new ConflictException("You have already applied to this job");
        }

        Instant now = Instant.now(clock);
        Application application = Application.builder()
                .job(job)
                .student(student)
                .resumeUrl(resolvedResumeUrl)
                .coverNote(effectiveRequest.coverNote())
                .status(ApplicationStatus.APPLIED)
                .appliedAt(now)
                .updatedAt(now)
                .build();

        try {
            Application saved = applicationRepository.saveAndFlush(application);
            return ApplicationResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("You have already applied to this job");
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<MyApplicationResponse> getMyApplications(Long studentId, int page, int size) {
        Pageable pageable = buildPageable(page, size);
        Page<MyApplicationResponse> result = applicationRepository.findByStudentId(studentId, pageable)
                .map(MyApplicationResponse::from);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public PageResponse<ApplicantResponse> getJobApplicants(
            Long recruiterId, Long jobId, ApplicationStatus status, int page, int size) {
        Pageable pageable = buildPageable(page, size);
        Job job = jobRepository.findByIdWithCompany(jobId)
                .orElseThrow(() -> new NotFoundException("Job not found"));
        if (!Objects.equals(job.getCompany().getRecruiterId(), recruiterId)) {
            throw new NotFoundException("Job not found");
        }

        Page<Application> applications = status == null
                ? applicationRepository.findByJobId(jobId, pageable)
                : applicationRepository.findByJobIdAndStatus(jobId, status, pageable);
        return PageResponse.from(applications.map(ApplicantResponse::from));
    }

    @Transactional
    public ApplicantResponse updateApplicationStatus(
            Long recruiterId, Long applicationId, ApplicationStatus nextStatus) {
        Application application = applicationRepository.findByIdWithDetails(applicationId)
                .orElseThrow(() -> new NotFoundException("Application not found"));

        if (!Objects.equals(application.getJob().getCompany().getRecruiterId(), recruiterId)) {
            throw new NotFoundException("Application not found");
        }

        ApplicationStatus currentStatus = application.getStatus();
        if (!isAllowedTransition(currentStatus, nextStatus)) {
            throw new ConflictException("Illegal status transition from " + currentStatus + " to " + nextStatus);
        }

        int updated = applicationRepository.updateStatusIfCurrent(
                applicationId, currentStatus, nextStatus, Instant.now(clock)
        );
        if (updated == 0) {
            applicationRepository.findByIdWithDetails(applicationId)
                    .orElseThrow(() -> new NotFoundException("Application not found"));
            throw new ConflictException("Application status has already changed");
        }

        Application reloaded = applicationRepository.findByIdWithDetails(applicationId)
                .orElseThrow(() -> new NotFoundException("Application not found"));
        return ApplicantResponse.from(reloaded);
    }

    static boolean isAllowedTransition(ApplicationStatus current, ApplicationStatus next) {
        if (current == null || next == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(current, Set.of()).contains(next);
    }

    private String resolveResumeUrl(Long studentId, User student, String requestedResumeUrl) {
        if (requestedResumeUrl != null) {
            if (!resumeUrlParser.isOwnedResumeUrl(requestedResumeUrl, studentId)) {
                throw new BadRequestException(
                        "Validation failed",
                        List.of(new ApiError.FieldError("resumeUrl", "must match your uploaded resume URL"))
                );
            }
            return requestedResumeUrl;
        }
        if (student.getResumeUrl() == null || student.getResumeUrl().isBlank()) {
            throw new BadRequestException(
                    "Validation failed",
                    List.of(new ApiError.FieldError("resumeUrl", "is required when profile has no resume"))
            );
        }
        return student.getResumeUrl();
    }

    private Pageable buildPageable(int page, int size) {
        if (page < 0) {
            throw new BadRequestException("page must be 0 or greater");
        }
        if (size < 1) {
            throw new BadRequestException("size must be 1 or greater");
        }
        return PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE), DEFAULT_SORT);
    }
}
