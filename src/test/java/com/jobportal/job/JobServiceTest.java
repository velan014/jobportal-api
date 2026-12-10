package com.jobportal.job;

import com.jobportal.application.ApplicationRepository;
import com.jobportal.application.JobApplicantCount;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.ConflictException;
import com.jobportal.common.NotFoundException;
import com.jobportal.common.PageResponse;
import com.jobportal.company.Company;
import com.jobportal.company.CompanyRepository;
import com.jobportal.security.UserPrincipal;
import com.jobportal.user.Role;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link JobService} and {@link JobSpecifications} without a live database.
 */
@ExtendWith(MockitoExtension.class)
class JobServiceTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-06T06:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, IST);
    private static final LocalDate TODAY = LocalDate.now(FIXED_CLOCK);

    @Mock
    private JobRepository jobRepository;

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private ApplicationRepository applicationRepository;

    private JobService jobService;

    @BeforeEach
    void setUp() {
        jobService = new JobService(jobRepository, companyRepository, applicationRepository, FIXED_CLOCK);
    }

    @Test
    void createWithoutCompanyThrowsConflict() {
        when(companyRepository.findByRecruiterId(10L)).thenReturn(Optional.empty());
        JobRequest request = validRequest(TODAY.plusDays(10));

        assertThatThrownBy(() -> jobService.createJob(10L, request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void createSuccessStartsPendingWithTrimmedFields() {
        Company company = company(1L, 10L);
        when(companyRepository.findByRecruiterId(10L)).thenReturn(Optional.of(company));
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> {
            Job j = inv.getArgument(0);
            j.setId(50L);
            return j;
        });

        JobRequest request = new JobRequest(
                "  Backend Engineer  ",
                "  Build scalable REST APIs with Java and Spring.  ",
                "   ",
                JobType.FULL_TIME,
                ExperienceLevel.JUNIOR,
                new BigDecimal("100000.00"),
                new BigDecimal("150000.00"),
                TODAY
        );

        JobResponse response = jobService.createJob(10L, request);

        assertThat(response.id()).isEqualTo(50L);
        assertThat(response.title()).isEqualTo("Backend Engineer");
        assertThat(response.location()).isNull();
        assertThat(response.status()).isEqualTo(JobStatus.PENDING);
        assertThat(response.createdAt()).isEqualTo(FIXED_INSTANT);
        assertThat(response.company().id()).isEqualTo(1L);
    }

    @Test
    void createWithPastDeadlineThrowsBadRequestWithDeadlineFieldError() {
        Company company = company(1L, 10L);
        when(companyRepository.findByRecruiterId(10L)).thenReturn(Optional.of(company));
        JobRequest request = validRequest(TODAY.minusDays(1));

        assertThatThrownBy(() -> jobService.createJob(10L, request))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> {
                    BadRequestException bre = (BadRequestException) ex;
                    assertThat(bre.getFieldErrors()).hasSize(1);
                    assertThat(bre.getFieldErrors().getFirst().field()).isEqualTo("deadline");
                });
    }

    @Test
    void updateByNonOwnerThrowsNotFound() {
        Job job = job(50L, company(1L, 10L), JobStatus.OPEN, TODAY.plusDays(5));
        when(jobRepository.findByIdWithCompany(50L)).thenReturn(Optional.of(job));

        assertThatThrownBy(() -> jobService.updateJob(99L, 50L, validRequest(TODAY.plusDays(5))))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void updateOpenJobStaysOpenAndAllowsUnchangedPastDeadline() {
        LocalDate pastDeadline = TODAY.minusDays(3);
        Job job = job(50L, company(1L, 10L), JobStatus.OPEN, pastDeadline);
        when(jobRepository.findByIdWithCompany(50L)).thenReturn(Optional.of(job));
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> inv.getArgument(0));

        JobRequest request = validRequest(pastDeadline);
        JobResponse response = jobService.updateJob(10L, 50L, request);

        assertThat(response.status()).isEqualTo(JobStatus.OPEN);
        assertThat(response.deadline()).isEqualTo(pastDeadline);
    }

    @Test
    void updateOpenJobRejectsChangedPastDeadlineWithFieldError() {
        LocalDate oldDeadline = TODAY.minusDays(3);
        LocalDate newPastDeadline = TODAY.minusDays(1);
        Job job = job(50L, company(1L, 10L), JobStatus.OPEN, oldDeadline);
        when(jobRepository.findByIdWithCompany(50L)).thenReturn(Optional.of(job));

        JobRequest request = validRequest(newPastDeadline);

        assertThatThrownBy(() -> jobService.updateJob(10L, 50L, request))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> {
                    BadRequestException bre = (BadRequestException) ex;
                    assertThat(bre.getFieldErrors()).hasSize(1);
                    assertThat(bre.getFieldErrors().getFirst().field()).isEqualTo("deadline");
                });
    }

    @Test
    void updateRejectedJobBecomesPendingAndClearsRejectionReason() {
        Job job = job(50L, company(1L, 10L), JobStatus.REJECTED, TODAY.plusDays(5));
        job.setRejectionReason("Missing salary details");
        when(jobRepository.findByIdWithCompany(50L)).thenReturn(Optional.of(job));
        when(jobRepository.save(any(Job.class))).thenAnswer(inv -> inv.getArgument(0));

        JobResponse response = jobService.updateJob(10L, 50L, validRequest(TODAY.plusDays(7)));

        assertThat(response.status()).isEqualTo(JobStatus.PENDING);
        assertThat(response.rejectionReason()).isNull();
    }

    @Test
    void updateClosedJobThrowsConflict() {
        Job job = job(50L, company(1L, 10L), JobStatus.CLOSED, TODAY.plusDays(5));
        when(jobRepository.findByIdWithCompany(50L)).thenReturn(Optional.of(job));

        assertThatThrownBy(() -> jobService.updateJob(10L, 50L, validRequest(TODAY.plusDays(5))))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void closeJobSetsClosedAndIsIdempotent() {
        Job openJob = job(50L, company(1L, 10L), JobStatus.OPEN, TODAY.plusDays(5));
        when(jobRepository.findByIdWithCompany(50L)).thenReturn(Optional.of(openJob));

        jobService.closeJob(10L, 50L);
        assertThat(openJob.getStatus()).isEqualTo(JobStatus.CLOSED);
        verify(jobRepository).save(openJob);

        Job closedJob = job(51L, company(1L, 10L), JobStatus.CLOSED, TODAY.plusDays(5));
        when(jobRepository.findByIdWithCompany(51L)).thenReturn(Optional.of(closedJob));

        jobService.closeJob(10L, 51L);
        verify(jobRepository, never()).save(closedJob);
    }

    @Test
    void viewNonOpenJobVisibilityRules() {
        Job pendingJob = job(50L, company(1L, 10L), JobStatus.PENDING, TODAY.plusDays(5));
        when(jobRepository.findByIdWithCompany(50L)).thenReturn(Optional.of(pendingJob));

        UserPrincipal stranger = new UserPrincipal(99L, "other@example.com", "h", Role.RECRUITER, false);
        UserPrincipal student = new UserPrincipal(20L, "student@example.com", "h", Role.STUDENT, false);
        UserPrincipal owner = new UserPrincipal(10L, "owner@example.com", "h", Role.RECRUITER, false);
        UserPrincipal admin = new UserPrincipal(1L, "admin@example.com", "h", Role.ADMIN, false);

        assertThatThrownBy(() -> jobService.getJobById(50L, null)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> jobService.getJobById(50L, stranger)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> jobService.getJobById(50L, student)).isInstanceOf(NotFoundException.class);

        assertThat(jobService.getJobById(50L, owner).id()).isEqualTo(50L);
        assertThat(jobService.getJobById(50L, admin).id()).isEqualTo(50L);
    }

    @Test
    void searchPublicJobsCapsSizeAt50AndSupportsMissingSortDirection() {
        when(jobRepository.findAll(any(Specification.class), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of()));

        PageResponse<JobResponse> result = jobService.searchPublicJobs(
                null, null, null, null, 0, 200, "title"
        );

        assertThat(result.content()).isEmpty();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(jobRepository).findAll(any(Specification.class), pageableCaptor.capture());
        Pageable captured = pageableCaptor.getValue();
        assertThat(captured.getPageSize()).isEqualTo(50);
        assertThat(captured.getSort().getOrderFor("title")).isNotNull();
        assertThat(captured.getSort().getOrderFor("title").getDirection()).isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void searchPublicJobsRejectsInvalidPagingAndInvalidSort() {
        assertThatThrownBy(() -> jobService.searchPublicJobs(null, null, null, null, -1, 10, "createdAt,desc"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> jobService.searchPublicJobs(null, null, null, null, 0, 0, "createdAt,desc"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> jobService.searchPublicJobs(null, null, null, null, 0, 10, "company,asc"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> jobService.searchPublicJobs(null, null, null, null, 0, 10, "title,sideways"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    @SuppressWarnings("unchecked")
    void publicSearchEscapesLikeWildcardsWithBackslashEscapeChar() {
        assertThat(JobSpecifications.escapeLike("100%_\\test")).isEqualTo("100\\%\\_\\\\test");

        Root<Job> root = mock(Root.class);
        CriteriaQuery<?> query = mock(CriteriaQuery.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        Path<Object> statusPath = mock(Path.class);
        Path<LocalDate> deadlinePath = mock(Path.class);
        Path<String> titlePath = mock(Path.class);
        Path<String> descriptionPath = mock(Path.class);
        Expression<String> titleLowerExpr = mock(Expression.class);
        Expression<String> descriptionLowerExpr = mock(Expression.class);
        Predicate predicate = mock(Predicate.class);

        doReturn(statusPath).when(root).get("status");
        doReturn(deadlinePath).when(root).get("deadline");
        doReturn(titlePath).when(root).get("title");
        doReturn(descriptionPath).when(root).get("description");
        doReturn(titleLowerExpr).when(cb).lower(titlePath);
        doReturn(descriptionLowerExpr).when(cb).lower(descriptionPath);
        doReturn(predicate).when(cb).equal(statusPath, JobStatus.OPEN);
        doReturn(predicate).when(cb).isNull(deadlinePath);
        doReturn(predicate).when(cb).greaterThanOrEqualTo(deadlinePath, TODAY);
        doReturn(predicate).when(cb).like(titleLowerExpr, "%100\\%%", '\\');
        doReturn(predicate).when(cb).like(descriptionLowerExpr, "%100\\%%", '\\');
        doReturn(predicate).when(cb).or(predicate, predicate);
        doReturn(predicate).when(cb).and(any(Predicate[].class));

        Specification<Job> spec = JobSpecifications.publicSearch("100%", null, null, null, TODAY);
        Predicate result = spec.toPredicate(root, query, cb);

        assertThat(result).isSameAs(predicate);
        verify(cb).like(titleLowerExpr, "%100\\%%", '\\');
        verify(cb).like(descriptionLowerExpr, "%100\\%%", '\\');
        verify(cb).greaterThanOrEqualTo(deadlinePath, TODAY);
    }

    @Test
    void getRecruiterJobsPopulatesApplicantCountsFromOneGroupedQuery() {
        Company company = company(1L, 10L);
        Job jobWithApplicants = job(50L, company, JobStatus.OPEN, TODAY.plusDays(5));
        Job jobWithoutApplicants = job(51L, company, JobStatus.PENDING, TODAY.plusDays(10));

        doReturn(new PageImpl<>(List.of(jobWithApplicants, jobWithoutApplicants)))
                .when(jobRepository).findByCompanyRecruiterId(eq(10L), any(Pageable.class));
        doReturn(List.of(new JobApplicantCount(50L, 4L)))
                .when(applicationRepository).countByJobIds(List.of(50L, 51L));

        PageResponse<RecruiterJobResponse> page = jobService.getRecruiterJobs(10L, null, 0, 10);

        assertThat(page.content()).hasSize(2);
        assertThat(page.content().get(0).id()).isEqualTo(50L);
        assertThat(page.content().get(0).applicantCount()).isEqualTo(4L);
        assertThat(page.content().get(1).id()).isEqualTo(51L);
        assertThat(page.content().get(1).applicantCount()).isZero();
        verify(applicationRepository).countByJobIds(List.of(50L, 51L));
    }

    private Company company(Long companyId, Long recruiterId) {
        return Company.builder()
                .id(companyId)
                .recruiterId(recruiterId)
                .name("Acme Corp")
                .location("Bengaluru")
                .build();
    }

    private Job job(Long id, Company company, JobStatus status, LocalDate deadline) {
        return Job.builder()
                .id(id)
                .company(company)
                .title("Backend Engineer")
                .description("Build scalable REST APIs with Java and Spring.")
                .location("Bengaluru")
                .jobType(JobType.FULL_TIME)
                .experienceLevel(ExperienceLevel.JUNIOR)
                .deadline(deadline)
                .status(status)
                .createdAt(FIXED_INSTANT)
                .updatedAt(FIXED_INSTANT)
                .build();
    }

    private JobRequest validRequest(LocalDate deadline) {
        return new JobRequest(
                "Backend Engineer",
                "Build scalable REST APIs with Java and Spring.",
                "Bengaluru",
                JobType.FULL_TIME,
                ExperienceLevel.JUNIOR,
                new BigDecimal("80000.00"),
                new BigDecimal("120000.00"),
                deadline
        );
    }
}
