package com.jobportal.admin;

import com.jobportal.common.BadRequestException;
import com.jobportal.common.ConflictException;
import com.jobportal.common.NotFoundException;
import com.jobportal.common.PageResponse;
import com.jobportal.company.Company;
import com.jobportal.job.ExperienceLevel;
import com.jobportal.job.Job;
import com.jobportal.job.JobRepository;
import com.jobportal.job.JobResponse;
import com.jobportal.job.JobStatus;
import com.jobportal.job.JobType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Unit tests for {@link AdminJobService} using Mockito mocks (no live database).
 */
@ExtendWith(MockitoExtension.class)
class AdminJobServiceTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Instant FIXED_INSTANT = Instant.parse("2026-12-06T06:00:00Z");
    private static final Clock FIXED_CLOCK = Clock.fixed(FIXED_INSTANT, IST);
    private static final LocalDate TODAY = LocalDate.now(FIXED_CLOCK);

    @Mock
    private JobRepository jobRepository;

    private AdminJobService adminJobService;

    @BeforeEach
    void setUp() {
        adminJobService = new AdminJobService(jobRepository, FIXED_CLOCK);
    }

    @Test
    void approvePendingBecomesOpenClearsReasonAndReturnsReloadedJob() {
        Job stalePending = job(50L, JobStatus.PENDING, TODAY.plusDays(5), "Old rejection");
        Job reloadedOpen = job(50L, JobStatus.OPEN, TODAY.plusDays(5), null);

        doReturn(Optional.of(stalePending), Optional.of(reloadedOpen))
                .when(jobRepository).findWithCompanyById(50L);
        doReturn(1).when(jobRepository).updateStatusIfCurrent(
                50L, JobStatus.PENDING, JobStatus.OPEN, null, FIXED_INSTANT
        );

        JobResponse response = adminJobService.reviewJob(
                1L, 50L, new ApprovalRequest(ApprovalDecision.APPROVE, "Should be ignored")
        );

        assertThat(response.status()).isEqualTo(JobStatus.OPEN);
        assertThat(response.rejectionReason()).isNull();
        verify(jobRepository).updateStatusIfCurrent(50L, JobStatus.PENDING, JobStatus.OPEN, null, FIXED_INSTANT);
    }

    @Test
    void approveWithPassedDeadlineThrowsConflictAndLeavesPending() {
        Job pendingExpired = job(50L, JobStatus.PENDING, TODAY.minusDays(1), null);
        doReturn(Optional.of(pendingExpired)).when(jobRepository).findWithCompanyById(50L);

        assertThatThrownBy(() -> adminJobService.reviewJob(
                1L, 50L, new ApprovalRequest(ApprovalDecision.APPROVE, null)
        ))
                .isInstanceOf(ConflictException.class);

        verify(jobRepository, never()).updateStatusIfCurrent(any(), any(), any(), any(), any());
    }

    @Test
    void rejectWithReasonSetsRejectedAndSavesTrimmedReason() {
        Job stalePending = job(50L, JobStatus.PENDING, TODAY.plusDays(5), null);
        Job reloadedRejected = job(50L, JobStatus.REJECTED, TODAY.plusDays(5), "Missing salary range");

        doReturn(Optional.of(stalePending), Optional.of(reloadedRejected))
                .when(jobRepository).findWithCompanyById(50L);
        doReturn(1).when(jobRepository).updateStatusIfCurrent(
                50L, JobStatus.PENDING, JobStatus.REJECTED, "Missing salary range", FIXED_INSTANT
        );

        JobResponse response = adminJobService.reviewJob(
                1L, 50L, new ApprovalRequest(ApprovalDecision.REJECT, "  Missing salary range  ")
        );

        assertThat(response.status()).isEqualTo(JobStatus.REJECTED);
        assertThat(response.rejectionReason()).isEqualTo("Missing salary range");
    }

    @Test
    void rejectWithoutReasonThrowsBadRequestWithReasonFieldError() {
        Job pending = job(50L, JobStatus.PENDING, TODAY.plusDays(5), null);
        doReturn(Optional.of(pending)).when(jobRepository).findWithCompanyById(50L);

        assertThatThrownBy(() -> adminJobService.reviewJob(
                1L, 50L, new ApprovalRequest(ApprovalDecision.REJECT, "   ")
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> {
                    BadRequestException bre = (BadRequestException) ex;
                    assertThat(bre.getFieldErrors()).hasSize(1);
                    assertThat(bre.getFieldErrors().getFirst().field()).isEqualTo("reason");
                });

        verify(jobRepository, never()).updateStatusIfCurrent(any(), any(), any(), any(), any());
    }

    @Test
    void reviewNonPendingJobThrowsConflict() {
        Job openJob = job(50L, JobStatus.OPEN, TODAY.plusDays(5), null);
        doReturn(Optional.of(openJob)).when(jobRepository).findWithCompanyById(50L);

        assertThatThrownBy(() -> adminJobService.reviewJob(
                1L, 50L, new ApprovalRequest(ApprovalDecision.APPROVE, null)
        )).isInstanceOf(ConflictException.class);

        assertThatThrownBy(() -> adminJobService.reviewJob(
                1L, 50L, new ApprovalRequest(ApprovalDecision.REJECT, "Not valid")
        )).isInstanceOf(ConflictException.class);
    }

    @Test
    void reviewUnknownJobIdThrowsNotFoundFirst() {
        doReturn(Optional.empty()).when(jobRepository).findWithCompanyById(999L);

        assertThatThrownBy(() -> adminJobService.reviewJob(
                1L, 999L, new ApprovalRequest(ApprovalDecision.REJECT, null)
        )).isInstanceOf(NotFoundException.class);
    }

    @Test
    void concurrentUpdateZeroRowsWhenJobStillExistsThrowsConflict() {
        Job pending = job(50L, JobStatus.PENDING, TODAY.plusDays(5), null);
        Job alreadyOpened = job(50L, JobStatus.OPEN, TODAY.plusDays(5), null);

        doReturn(Optional.of(pending), Optional.of(alreadyOpened))
                .when(jobRepository).findWithCompanyById(50L);
        doReturn(0).when(jobRepository).updateStatusIfCurrent(
                50L, JobStatus.PENDING, JobStatus.OPEN, null, FIXED_INSTANT
        );

        assertThatThrownBy(() -> adminJobService.reviewJob(
                1L, 50L, new ApprovalRequest(ApprovalDecision.APPROVE, null)
        )).isInstanceOf(ConflictException.class);
    }

    @Test
    void concurrentUpdateZeroRowsWhenJobDeletedThrowsNotFound() {
        Job pending = job(50L, JobStatus.PENDING, TODAY.plusDays(5), null);

        doReturn(Optional.of(pending), Optional.empty())
                .when(jobRepository).findWithCompanyById(50L);
        doReturn(0).when(jobRepository).updateStatusIfCurrent(
                50L, JobStatus.PENDING, JobStatus.OPEN, null, FIXED_INSTANT
        );

        assertThatThrownBy(() -> adminJobService.reviewJob(
                1L, 50L, new ApprovalRequest(ApprovalDecision.APPROVE, null)
        )).isInstanceOf(NotFoundException.class);
    }

    @Test
    void listJobsDefaultsToPendingOldestFirstAndCapsSizeAt50() {
        doReturn(new PageImpl<>(List.of())).when(jobRepository).findByStatus(eq(JobStatus.PENDING), any(Pageable.class));

        PageResponse<JobResponse> page = adminJobService.listJobs(null, 0, 100);

        assertThat(page.content()).isEmpty();
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(jobRepository).findByStatus(eq(JobStatus.PENDING), pageableCaptor.capture());
        Pageable captured = pageableCaptor.getValue();
        assertThat(captured.getPageSize()).isEqualTo(50);
        assertThat(captured.getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.ASC);
        assertThat(captured.getSort().getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.ASC);
    }

    @Test
    void listJobsNonPendingOrdersNewestFirst() {
        doReturn(new PageImpl<>(List.of())).when(jobRepository).findByStatus(eq(JobStatus.OPEN), any(Pageable.class));

        adminJobService.listJobs(JobStatus.OPEN, 0, 10);

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(jobRepository).findByStatus(eq(JobStatus.OPEN), pageableCaptor.capture());
        Pageable captured = pageableCaptor.getValue();
        assertThat(captured.getSort().getOrderFor("createdAt").getDirection()).isEqualTo(Sort.Direction.DESC);
        assertThat(captured.getSort().getOrderFor("id").getDirection()).isEqualTo(Sort.Direction.DESC);
    }

    @Test
    void listJobsRejectsInvalidPageAndSize() {
        assertThatThrownBy(() -> adminJobService.listJobs(JobStatus.PENDING, -1, 10))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> adminJobService.listJobs(JobStatus.PENDING, 0, 0))
                .isInstanceOf(BadRequestException.class);
    }

    private Job job(Long id, JobStatus status, LocalDate deadline, String rejectionReason) {
        Company company = Company.builder()
                .id(1L)
                .recruiterId(10L)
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
                .rejectionReason(rejectionReason)
                .createdAt(FIXED_INSTANT)
                .updatedAt(FIXED_INSTANT)
                .build();
    }
}
