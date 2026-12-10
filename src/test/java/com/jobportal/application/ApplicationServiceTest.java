package com.jobportal.application;

import com.jobportal.common.BadRequestException;
import com.jobportal.common.ConflictException;
import com.jobportal.common.NotFoundException;
import com.jobportal.common.PageResponse;
import com.jobportal.company.Company;
import com.jobportal.file.ResumeUrlParser;
import com.jobportal.file.StorageProperties;
import com.jobportal.job.ExperienceLevel;
import com.jobportal.job.Job;
import com.jobportal.job.JobRepository;
import com.jobportal.job.JobStatus;
import com.jobportal.job.JobType;
import com.jobportal.user.Role;
import com.jobportal.user.User;
import com.jobportal.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * Unit tests for {@link ApplicationService} using Mockito mocks (no live database).
 */
@ExtendWith(MockitoExtension.class)
class ApplicationServiceTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-10T06:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, IST);
    private static final LocalDate TODAY = LocalDate.now(FIXED_CLOCK);
    private static final String SUPABASE_URL = "https://proj.supabase.co";
    private static final String OWN_RESUME_URL =
            SUPABASE_URL + "/storage/v1/object/resumes/20/11111111-1111-1111-1111-111111111111.pdf";
    private static final String OTHER_RESUME_URL =
            SUPABASE_URL + "/storage/v1/object/resumes/20/22222222-2222-2222-2222-222222222222.pdf";
    private static final String FOREIGN_RESUME_URL =
            SUPABASE_URL + "/storage/v1/object/resumes/99/33333333-3333-3333-3333-333333333333.pdf";

    @Mock
    private ApplicationRepository applicationRepository;

    @Mock
    private JobRepository jobRepository;

    @Mock
    private UserRepository userRepository;

    private ApplicationService applicationService;

    @BeforeEach
    void setUp() {
        ResumeUrlParser parser = new ResumeUrlParser(new StorageProperties(SUPABASE_URL, "key", "resumes"));
        applicationService = new ApplicationService(
                applicationRepository, jobRepository, userRepository, parser, FIXED_CLOCK
        );
    }

    @Test
    void applySuccessUsesProfileResumeAndTrimsCoverNote() {
        Job openJob = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);

        doReturn(Optional.of(openJob)).when(jobRepository).findByIdWithCompany(50L);
        doReturn(Optional.of(student)).when(userRepository).findById(20L);
        doReturn(false).when(applicationRepository).existsByJobIdAndStudentId(50L, 20L);
        doReturn(application(100L, openJob, student, OWN_RESUME_URL, "Interested!", ApplicationStatus.APPLIED))
                .when(applicationRepository).saveAndFlush(any(Application.class));

        ApplicationResponse response = applicationService.applyToJob(
                20L, 50L, new ApplyRequest(null, "  Interested!  ")
        );

        assertThat(response.applicationId()).isEqualTo(100L);
        assertThat(response.status()).isEqualTo(ApplicationStatus.APPLIED);
        assertThat(response.resumeUrl()).isEqualTo(OWN_RESUME_URL);
        assertThat(response.coverNote()).isEqualTo("Interested!");
        assertThat(response.job().id()).isEqualTo(50L);
        assertThat(response.job().companyName()).isEqualTo("Acme Corp");
    }

    @Test
    void applySuccessWithExplicitOwnedResumeUrl() {
        Job openJob = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);

        doReturn(Optional.of(openJob)).when(jobRepository).findByIdWithCompany(50L);
        doReturn(Optional.of(student)).when(userRepository).findById(20L);
        doReturn(false).when(applicationRepository).existsByJobIdAndStudentId(50L, 20L);
        doReturn(application(101L, openJob, student, OTHER_RESUME_URL, null, ApplicationStatus.APPLIED))
                .when(applicationRepository).saveAndFlush(any(Application.class));

        ApplicationResponse response = applicationService.applyToJob(
                20L, 50L, new ApplyRequest(OTHER_RESUME_URL, "   ")
        );

        assertThat(response.resumeUrl()).isEqualTo(OTHER_RESUME_URL);
        assertThat(response.coverNote()).isNull();
    }

    @Test
    void applyToPendingOrRejectedJobThrowsNotFound() {
        doReturn(Optional.of(job(50L, 10L, JobStatus.PENDING, TODAY.plusDays(5))))
                .when(jobRepository).findByIdWithCompany(50L);
        doReturn(Optional.of(job(51L, 10L, JobStatus.REJECTED, TODAY.plusDays(5))))
                .when(jobRepository).findByIdWithCompany(51L);

        assertThatThrownBy(() -> applicationService.applyToJob(20L, 50L, new ApplyRequest(null, null)))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> applicationService.applyToJob(20L, 51L, new ApplyRequest(null, null)))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void applyToClosedOrExpiredJobThrowsBadRequest() {
        doReturn(Optional.of(job(50L, 10L, JobStatus.CLOSED, TODAY.plusDays(5))))
                .when(jobRepository).findByIdWithCompany(50L);
        doReturn(Optional.of(job(51L, 10L, JobStatus.OPEN, TODAY.minusDays(1))))
                .when(jobRepository).findByIdWithCompany(51L);

        assertThatThrownBy(() -> applicationService.applyToJob(20L, 50L, new ApplyRequest(null, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("This job is not accepting applications");

        assertThatThrownBy(() -> applicationService.applyToJob(20L, 51L, new ApplyRequest(null, null)))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("This job is not accepting applications");
    }

    @Test
    void applyTwiceThrowsConflict() {
        Job openJob = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);

        doReturn(Optional.of(openJob)).when(jobRepository).findByIdWithCompany(50L);
        doReturn(Optional.of(student)).when(userRepository).findById(20L);
        doReturn(true).when(applicationRepository).existsByJobIdAndStudentId(50L, 20L);

        assertThatThrownBy(() -> applicationService.applyToJob(20L, 50L, new ApplyRequest(null, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void applyConcurrentConstraintViolationThrowsConflict() {
        Job openJob = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);

        doReturn(Optional.of(openJob)).when(jobRepository).findByIdWithCompany(50L);
        doReturn(Optional.of(student)).when(userRepository).findById(20L);
        doReturn(false).when(applicationRepository).existsByJobIdAndStudentId(50L, 20L);
        doThrow(new DataIntegrityViolationException("duplicate key"))
                .when(applicationRepository).saveAndFlush(any(Application.class));

        assertThatThrownBy(() -> applicationService.applyToJob(20L, 50L, new ApplyRequest(null, null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void applyWithNoResumeThrowsBadRequestWithFieldError() {
        Job openJob = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User studentWithoutResume = student(20L, null);

        doReturn(Optional.of(openJob)).when(jobRepository).findByIdWithCompany(50L);
        doReturn(Optional.of(studentWithoutResume)).when(userRepository).findById(20L);

        assertThatThrownBy(() -> applicationService.applyToJob(20L, 50L, new ApplyRequest(null, null)))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> {
                    BadRequestException bre = (BadRequestException) ex;
                    assertThat(bre.getFieldErrors()).hasSize(1);
                    assertThat(bre.getFieldErrors().getFirst().field()).isEqualTo("resumeUrl");
                });
    }

    @Test
    void applyWithOtherStudentResumeUrlThrowsBadRequestWithFieldError() {
        Job openJob = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);

        doReturn(Optional.of(openJob)).when(jobRepository).findByIdWithCompany(50L);
        doReturn(Optional.of(student)).when(userRepository).findById(20L);

        assertThatThrownBy(() -> applicationService.applyToJob(20L, 50L, new ApplyRequest(FOREIGN_RESUME_URL, null)))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> {
                    BadRequestException bre = (BadRequestException) ex;
                    assertThat(bre.getFieldErrors()).hasSize(1);
                    assertThat(bre.getFieldErrors().getFirst().field()).isEqualTo("resumeUrl");
                });
    }

    @Test
    void getMyApplicationsOrdersNewestFirstAndCapsSizeAt50() {
        Job openJob = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);
        Application app = application(100L, openJob, student, OWN_RESUME_URL, "Hi", ApplicationStatus.APPLIED);

        doReturn(new PageImpl<>(List.of(app))).when(applicationRepository).findByStudentId(eq(20L), any(Pageable.class));

        PageResponse<MyApplicationResponse> page = applicationService.getMyApplications(20L, 0, 100);

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().getFirst().job().status()).isEqualTo(JobStatus.OPEN);

        ArgumentCaptor<Pageable> captor = ArgumentCaptor.forClass(Pageable.class);
        verify(applicationRepository).findByStudentId(eq(20L), captor.capture());
        Pageable captured = captor.getValue();
        assertThat(captured.getPageSize()).isEqualTo(50);
        assertThat(captured.getSort().getOrderFor("appliedAt").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(captured.getSort().getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void getJobApplicantsByNonOwnerThrowsNotFound() {
        Job job = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        doReturn(Optional.of(job)).when(jobRepository).findByIdWithCompany(50L);

        assertThatThrownBy(() -> applicationService.getJobApplicants(99L, 50L, null, 0, 10))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void getJobApplicantsByOwnerReturnsApplicantsWithMinimalStudentSummary() {
        Job job = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);
        Application app = application(100L, job, student, OWN_RESUME_URL, "Hi", ApplicationStatus.SHORTLISTED);

        doReturn(Optional.of(job)).when(jobRepository).findByIdWithCompany(50L);
        doReturn(new PageImpl<>(List.of(app)))
                .when(applicationRepository).findByJobIdAndStatus(eq(50L), eq(ApplicationStatus.SHORTLISTED), any(Pageable.class));

        PageResponse<ApplicantResponse> page = applicationService.getJobApplicants(
                10L, 50L, ApplicationStatus.SHORTLISTED, 0, 10
        );

        assertThat(page.content()).hasSize(1);
        ApplicantResponse item = page.content().getFirst();
        assertThat(item.applicationId()).isEqualTo(100L);
        assertThat(item.student().id()).isEqualTo(20L);
        assertThat(item.student().name()).isEqualTo("Alice Student");
        assertThat(item.student().email()).isEqualTo("alice@example.com");
    }

    @Test
    void transitionMatrixAllowsOnlySpecifiedTransitions() {
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.APPLIED, ApplicationStatus.SHORTLISTED)).isTrue();
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.APPLIED, ApplicationStatus.REJECTED)).isTrue();
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.SHORTLISTED, ApplicationStatus.HIRED)).isTrue();
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.SHORTLISTED, ApplicationStatus.REJECTED)).isTrue();

        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.APPLIED, ApplicationStatus.APPLIED)).isFalse();
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.APPLIED, ApplicationStatus.HIRED)).isFalse();
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.SHORTLISTED, ApplicationStatus.APPLIED)).isFalse();
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.SHORTLISTED, ApplicationStatus.SHORTLISTED)).isFalse();
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.HIRED, ApplicationStatus.REJECTED)).isFalse();
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.HIRED, ApplicationStatus.HIRED)).isFalse();
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.REJECTED, ApplicationStatus.SHORTLISTED)).isFalse();
        assertThat(ApplicationService.isAllowedTransition(ApplicationStatus.REJECTED, ApplicationStatus.REJECTED)).isFalse();
    }

    @Test
    void updateStatusAllowedTransitionsSucceedIncludingClosedJob() {
        Job closedJob = job(50L, 10L, JobStatus.CLOSED, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);

        Application appApplied = application(100L, closedJob, student, OWN_RESUME_URL, null, ApplicationStatus.APPLIED);
        Application appShortlisted = application(100L, closedJob, student, OWN_RESUME_URL, null, ApplicationStatus.SHORTLISTED);

        doReturn(Optional.of(appApplied), Optional.of(appShortlisted))
                .when(applicationRepository).findByIdWithDetails(100L);
        doReturn(1).when(applicationRepository).updateStatusIfCurrent(
                100L, ApplicationStatus.APPLIED, ApplicationStatus.SHORTLISTED, FIXED_INSTANT
        );

        ApplicantResponse res1 = applicationService.updateApplicationStatus(10L, 100L, ApplicationStatus.SHORTLISTED);
        assertThat(res1.status()).isEqualTo(ApplicationStatus.SHORTLISTED);

        Application appHired = application(100L, closedJob, student, OWN_RESUME_URL, null, ApplicationStatus.HIRED);
        doReturn(Optional.of(appShortlisted), Optional.of(appHired))
                .when(applicationRepository).findByIdWithDetails(100L);
        doReturn(1).when(applicationRepository).updateStatusIfCurrent(
                100L, ApplicationStatus.SHORTLISTED, ApplicationStatus.HIRED, FIXED_INSTANT
        );

        ApplicantResponse res2 = applicationService.updateApplicationStatus(10L, 100L, ApplicationStatus.HIRED);
        assertThat(res2.status()).isEqualTo(ApplicationStatus.HIRED);
    }

    @Test
    void updateStatusForbiddenTransitionsThrowConflict() {
        Job job = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);

        doReturn(Optional.of(application(100L, job, student, OWN_RESUME_URL, null, ApplicationStatus.APPLIED)))
                .when(applicationRepository).findByIdWithDetails(100L);
        assertThatThrownBy(() -> applicationService.updateApplicationStatus(10L, 100L, ApplicationStatus.HIRED))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> applicationService.updateApplicationStatus(10L, 100L, ApplicationStatus.APPLIED))
                .isInstanceOf(ConflictException.class);

        doReturn(Optional.of(application(101L, job, student, OWN_RESUME_URL, null, ApplicationStatus.HIRED)))
                .when(applicationRepository).findByIdWithDetails(101L);
        assertThatThrownBy(() -> applicationService.updateApplicationStatus(10L, 101L, ApplicationStatus.REJECTED))
                .isInstanceOf(ConflictException.class);

        doReturn(Optional.of(application(102L, job, student, OWN_RESUME_URL, null, ApplicationStatus.REJECTED)))
                .when(applicationRepository).findByIdWithDetails(102L);
        assertThatThrownBy(() -> applicationService.updateApplicationStatus(10L, 102L, ApplicationStatus.SHORTLISTED))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void updateStatusByNonOwnerThrowsNotFound() {
        Job job = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);
        doReturn(Optional.of(application(100L, job, student, OWN_RESUME_URL, null, ApplicationStatus.APPLIED)))
                .when(applicationRepository).findByIdWithDetails(100L);

        assertThatThrownBy(() -> applicationService.updateApplicationStatus(99L, 100L, ApplicationStatus.SHORTLISTED))
                .isInstanceOf(NotFoundException.class);
    }

    @Test
    void updateStatusConditionalZeroRowsHandlesConflictAndNotFound() {
        Job job = job(50L, 10L, JobStatus.OPEN, TODAY.plusDays(5));
        User student = student(20L, OWN_RESUME_URL);
        Application applied = application(100L, job, student, OWN_RESUME_URL, null, ApplicationStatus.APPLIED);
        Application alreadyShortlisted = application(100L, job, student, OWN_RESUME_URL, null, ApplicationStatus.SHORTLISTED);

        doReturn(Optional.of(applied), Optional.of(alreadyShortlisted))
                .when(applicationRepository).findByIdWithDetails(100L);
        doReturn(0).when(applicationRepository).updateStatusIfCurrent(
                100L, ApplicationStatus.APPLIED, ApplicationStatus.SHORTLISTED, FIXED_INSTANT
        );

        assertThatThrownBy(() -> applicationService.updateApplicationStatus(10L, 100L, ApplicationStatus.SHORTLISTED))
                .isInstanceOf(ConflictException.class);

        doReturn(Optional.of(applied), Optional.empty())
                .when(applicationRepository).findByIdWithDetails(100L);

        assertThatThrownBy(() -> applicationService.updateApplicationStatus(10L, 100L, ApplicationStatus.SHORTLISTED))
                .isInstanceOf(NotFoundException.class);
    }

    private Job job(Long id, Long recruiterId, JobStatus status, LocalDate deadline) {
        Company company = Company.builder()
                .id(1L)
                .recruiterId(recruiterId)
                .name("Acme Corp")
                .location("Bengaluru")
                .build();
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

    private User student(Long id, String resumeUrl) {
        return User.builder()
                .id(id)
                .name("Alice Student")
                .email("alice@example.com")
                .passwordHash("secret-hash")
                .role(Role.STUDENT)
                .resumeUrl(resumeUrl)
                .blocked(false)
                .build();
    }

    private Application application(
            Long id,
            Job job,
            User student,
            String resumeUrl,
            String coverNote,
            ApplicationStatus status) {
        return Application.builder()
                .id(id)
                .job(job)
                .student(student)
                .resumeUrl(resumeUrl)
                .coverNote(coverNote)
                .status(status)
                .appliedAt(FIXED_INSTANT)
                .updatedAt(FIXED_INSTANT)
                .build();
    }
}
