package com.jobportal.admin;

import com.jobportal.common.ApiError;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.ConflictException;
import com.jobportal.common.GlobalExceptionHandler;
import com.jobportal.common.PageResponse;
import com.jobportal.config.CorsConfig;
import com.jobportal.config.SecurityConfig;
import com.jobportal.job.ExperienceLevel;
import com.jobportal.job.JobResponse;
import com.jobportal.job.JobStatus;
import com.jobportal.job.JobType;
import com.jobportal.security.CustomUserDetailsService;
import com.jobportal.security.JwtAuthFilter;
import com.jobportal.security.JwtService;
import com.jobportal.security.RestAccessDeniedHandler;
import com.jobportal.security.RestAuthenticationEntryPoint;
import com.jobportal.user.Role;
import com.jobportal.user.User;
import com.jobportal.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc slice tests for admin job moderation endpoints and role checks without a live database.
 */
@WebMvcTest(
        controllers = AdminJobController.class,
        properties = {
                "app.cors.allowed-origin=http://localhost:5173",
                "app.jwt.secret=test-only-dummy-jwt-secret-key-at-least-32-bytes-long",
                "app.jwt.expiry-seconds=3600"
        }
)
@Import({
        SecurityConfig.class,
        CorsConfig.class,
        CustomUserDetailsService.class,
        JwtService.class,
        JwtAuthFilter.class,
        RestAuthenticationEntryPoint.class,
        RestAccessDeniedHandler.class,
        GlobalExceptionHandler.class
})
class AdminJobControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AdminJobService adminJobService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void listJobsWithoutTokenReturns401() throws Exception {
        mockMvc.perform(get("/api/admin/jobs"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void listJobsAsRecruiterOrStudentReturns403() throws Exception {
        String recruiterToken = tokenForUser(10L, Role.RECRUITER);
        String studentToken = tokenForUser(20L, Role.STUDENT);

        mockMvc.perform(get("/api/admin/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(get("/api/admin/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void listJobsAsAdminDefaultsToPendingAndReturns200() throws Exception {
        String adminToken = tokenForUser(1L, Role.ADMIN);
        PageResponse<JobResponse> page = new PageResponse<>(
                List.of(sampleResponse(JobStatus.PENDING, null)), 0, 10, 1, 1
        );
        doReturn(page).when(adminJobService).listJobs(JobStatus.PENDING, 0, 10);

        mockMvc.perform(get("/api/admin/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(50L))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.content[0].company.name").value("Acme Corp"));
    }

    @Test
    void listJobsWithInvalidStatusReturns400ApiError() throws Exception {
        String adminToken = tokenForUser(1L, Role.ADMIN);

        mockMvc.perform(get("/api/admin/jobs")
                        .param("status", "UNKNOWN_STATUS")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("status"));
    }

    @Test
    void reviewJobWithoutTokenReturns401() throws Exception {
        mockMvc.perform(patch("/api/admin/jobs/50/approval")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new ApprovalRequest(ApprovalDecision.APPROVE, null))))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void reviewJobAsRecruiterOrStudentReturns403() throws Exception {
        String recruiterToken = tokenForUser(10L, Role.RECRUITER);
        String studentToken = tokenForUser(20L, Role.STUDENT);
        String payload = jsonMapper.writeValueAsString(new ApprovalRequest(ApprovalDecision.APPROVE, null));

        mockMvc.perform(patch("/api/admin/jobs/50/approval")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(patch("/api/admin/jobs/50/approval")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void reviewJobAsAdminApproveReturns200() throws Exception {
        String adminToken = tokenForUser(1L, Role.ADMIN);
        doReturn(sampleResponse(JobStatus.OPEN, null))
                .when(adminJobService).reviewJob(eq(1L), eq(50L), any(ApprovalRequest.class));

        mockMvc.perform(patch("/api/admin/jobs/50/approval")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new ApprovalRequest(ApprovalDecision.APPROVE, null))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(50L))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void reviewJobWithInvalidDecisionReturns400ApiError() throws Exception {
        String adminToken = tokenForUser(1L, Role.ADMIN);

        mockMvc.perform(patch("/api/admin/jobs/50/approval")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"HOLD\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/admin/jobs/50/approval"));
    }

    @Test
    void reviewJobRejectWithoutReasonReturns400WithFieldError() throws Exception {
        String adminToken = tokenForUser(1L, Role.ADMIN);
        doThrow(new BadRequestException(
                "Validation failed",
                List.of(new ApiError.FieldError("reason", "must not be blank when rejecting a job"))
        )).when(adminJobService).reviewJob(eq(1L), eq(50L), any(ApprovalRequest.class));

        mockMvc.perform(patch("/api/admin/jobs/50/approval")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"REJECT\",\"reason\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
    }

    @Test
    void reviewJobConflictReturns409ApiError() throws Exception {
        String adminToken = tokenForUser(1L, Role.ADMIN);
        doThrow(new ConflictException("Only PENDING jobs can be approved or rejected"))
                .when(adminJobService).reviewJob(eq(1L), eq(50L), any(ApprovalRequest.class));

        mockMvc.perform(patch("/api/admin/jobs/50/approval")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new ApprovalRequest(ApprovalDecision.APPROVE, null))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    private String tokenForUser(Long id, Role role) {
        User user = User.builder()
                .id(id)
                .name("Test User")
                .email("user" + id + "@example.com")
                .passwordHash("hash")
                .role(role)
                .blocked(false)
                .build();
        doReturn(Optional.of(user)).when(userRepository).findById(id);
        return jwtService.generateToken(user);
    }

    private JobResponse sampleResponse(JobStatus status, String rejectionReason) {
        return new JobResponse(
                50L,
                "Backend Engineer",
                "Build scalable REST APIs with Java and Spring.",
                "Bengaluru",
                JobType.FULL_TIME,
                ExperienceLevel.JUNIOR,
                new BigDecimal("80000.00"),
                new BigDecimal("120000.00"),
                LocalDate.of(2026, 12, 31),
                status,
                rejectionReason,
                Instant.parse("2026-12-06T06:00:00Z"),
                new JobResponse.CompanySummary(1L, "Acme Corp", "Bengaluru")
        );
    }
}
