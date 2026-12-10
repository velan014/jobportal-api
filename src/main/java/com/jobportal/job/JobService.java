package com.jobportal.job;

import com.jobportal.application.ApplicationRepository;
import com.jobportal.application.JobApplicantCount;
import com.jobportal.common.ApiError;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.ConflictException;
import com.jobportal.common.NotFoundException;
import com.jobportal.common.PageResponse;
import com.jobportal.company.Company;
import com.jobportal.company.CompanyRepository;
import com.jobportal.security.UserPrincipal;
import com.jobportal.user.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Service handling public job search, job visibility rules, and recruiter job CRUD.
 */
@Service
public class JobService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final Set<String> ALLOWED_SORT_FIELDS = Set.of("createdAt", "title", "salaryMin", "deadline");

    private final JobRepository jobRepository;
    private final CompanyRepository companyRepository;
    private final ApplicationRepository applicationRepository;
    private final Clock clock;

    public JobService(
            JobRepository jobRepository,
            CompanyRepository companyRepository,
            ApplicationRepository applicationRepository,
            Clock clock) {
        this.jobRepository = jobRepository;
        this.companyRepository = companyRepository;
        this.applicationRepository = applicationRepository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<JobResponse> searchPublicJobs(
            String keyword,
            String location,
            JobType jobType,
            ExperienceLevel experienceLevel,
            int page,
            int size,
            String sort) {
        Pageable pageable = PageRequest.of(
                validatePage(page),
                normalizeSize(size),
                parseSort(sort)
        );
        LocalDate today = LocalDate.now(clock);
        Specification<Job> spec = JobSpecifications.publicSearch(
                keyword, location, jobType, experienceLevel, today
        );
        Page<JobResponse> result = jobRepository.findAll(spec, pageable).map(JobResponse::from);
        return PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public JobResponse getJobById(Long jobId, UserPrincipal caller) {
        Job job = findJobWithCompanyOrThrow(jobId);
        if (job.getStatus() == JobStatus.OPEN) {
            return JobResponse.from(job);
        }
        if (canViewNonOpenJob(job, caller)) {
            return JobResponse.from(job);
        }
        throw new NotFoundException("Job not found");
    }

    @Transactional
    public JobResponse createJob(Long recruiterId, JobRequest request) {
        Company company = companyRepository.findByRecruiterId(recruiterId)
                .orElseThrow(() -> new ConflictException("Create a company profile before posting a job"));

        validateDeadlineNotPast(request.deadline());

        Instant now = Instant.now(clock);
        Job job = Job.builder()
                .company(company)
                .title(request.title())
                .description(request.description())
                .location(request.location())
                .jobType(request.jobType())
                .experienceLevel(request.experienceLevel())
                .salaryMin(request.salaryMin())
                .salaryMax(request.salaryMax())
                .deadline(request.deadline())
                .status(JobStatus.PENDING)
                .createdAt(now)
                .updatedAt(now)
                .build();

        Job saved = jobRepository.save(job);
        return JobResponse.from(saved);
    }

    @Transactional
    public JobResponse updateJob(Long recruiterId, Long jobId, JobRequest request) {
        Job job = findOwnedJobOrThrow(recruiterId, jobId);
        if (job.getStatus() == JobStatus.CLOSED) {
            throw new ConflictException("Closed jobs cannot be updated");
        }

        if (!Objects.equals(request.deadline(), job.getDeadline())) {
            validateDeadlineNotPast(request.deadline());
        }

        job.setTitle(request.title());
        job.setDescription(request.description());
        job.setLocation(request.location());
        job.setJobType(request.jobType());
        job.setExperienceLevel(request.experienceLevel());
        job.setSalaryMin(request.salaryMin());
        job.setSalaryMax(request.salaryMax());
        job.setDeadline(request.deadline());

        if (job.getStatus() == JobStatus.REJECTED) {
            job.setStatus(JobStatus.PENDING);
            job.setRejectionReason(null);
        }

        job.setUpdatedAt(Instant.now(clock));
        Job saved = jobRepository.save(job);
        return JobResponse.from(saved);
    }

    @Transactional
    public void closeJob(Long recruiterId, Long jobId) {
        Job job = findOwnedJobOrThrow(recruiterId, jobId);
        if (job.getStatus() == JobStatus.CLOSED) {
            return;
        }
        job.setStatus(JobStatus.CLOSED);
        job.setUpdatedAt(Instant.now(clock));
        jobRepository.save(job);
    }

    @Transactional(readOnly = true)
    public PageResponse<RecruiterJobResponse> getRecruiterJobs(Long recruiterId, JobStatus status, int page, int size) {
        Pageable pageable = PageRequest.of(
                validatePage(page),
                normalizeSize(size),
                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))
        );
        Page<Job> jobs = status == null
                ? jobRepository.findByCompanyRecruiterId(recruiterId, pageable)
                : jobRepository.findByCompanyRecruiterIdAndStatus(recruiterId, status, pageable);

        Map<Long, Long> applicantCounts = loadApplicantCounts(jobs.getContent());
        Page<RecruiterJobResponse> mapped = jobs.map(
                job -> RecruiterJobResponse.from(job, applicantCounts.getOrDefault(job.getId(), 0L))
        );
        return PageResponse.from(mapped);
    }

    private Map<Long, Long> loadApplicantCounts(List<Job> jobs) {
        if (jobs.isEmpty()) {
            return Map.of();
        }
        List<Long> jobIds = jobs.stream().map(Job::getId).toList();
        return applicationRepository.countByJobIds(jobIds).stream()
                .collect(Collectors.toMap(JobApplicantCount::jobId, JobApplicantCount::count));
    }

    private Job findJobWithCompanyOrThrow(Long jobId) {
        return jobRepository.findByIdWithCompany(jobId)
                .orElseThrow(() -> new NotFoundException("Job not found"));
    }

    private Job findOwnedJobOrThrow(Long recruiterId, Long jobId) {
        Job job = findJobWithCompanyOrThrow(jobId);
        if (!isOwnedByRecruiter(job, recruiterId)) {
            throw new NotFoundException("Job not found");
        }
        return job;
    }

    private boolean canViewNonOpenJob(Job job, UserPrincipal caller) {
        if (caller == null) {
            return false;
        }
        if (caller.getRole() == Role.ADMIN) {
            return true;
        }
        return caller.getRole() == Role.RECRUITER && isOwnedByRecruiter(job, caller.getId());
    }

    private boolean isOwnedByRecruiter(Job job, Long recruiterId) {
        return Objects.equals(job.getCompany().getRecruiterId(), recruiterId);
    }

    private void validateDeadlineNotPast(LocalDate deadline) {
        if (deadline != null && deadline.isBefore(LocalDate.now(clock))) {
            throw new BadRequestException(
                    "Validation failed",
                    List.of(new ApiError.FieldError("deadline", "must be today or in the future"))
            );
        }
    }

    private int validatePage(int page) {
        if (page < 0) {
            throw new BadRequestException("page must be 0 or greater");
        }
        return page;
    }

    private int normalizeSize(int size) {
        if (size < 1) {
            throw new BadRequestException("size must be 1 or greater");
        }
        return Math.min(size, MAX_PAGE_SIZE);
    }

    private Sort parseSort(String sort) {
        if (sort == null || sort.isBlank()) {
            throw new BadRequestException("Invalid sort parameter");
        }
        String[] parts = sort.trim().split(",", -1);
        if (parts.length > 2) {
            throw new BadRequestException("Invalid sort parameter");
        }
        String field = parts[0].trim();
        if (!ALLOWED_SORT_FIELDS.contains(field)) {
            throw new BadRequestException("Invalid sort field: " + field);
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length == 2) {
            String dir = parts[1].trim().toLowerCase(Locale.ROOT);
            if ("asc".equals(dir)) {
                direction = Sort.Direction.ASC;
            } else if ("desc".equals(dir)) {
                direction = Sort.Direction.DESC;
            } else {
                throw new BadRequestException("Invalid sort direction: " + parts[1].trim());
            }
        }
        return Sort.by(direction, field);
    }
}
