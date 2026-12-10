package com.jobportal.job;

import com.jobportal.common.ApiError;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.GlobalExceptionHandler;
import com.jobportal.common.NotFoundException;
import com.jobportal.common.PageResponse;
import com.jobportal.config.CorsConfig;
import com.jobportal.config.SecurityConfig;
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
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc slice tests for job endpoints, public optional-auth handling, and role checks without a live database.
 */
@WebMvcTest(
        controllers = JobController.class,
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
class JobControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private JobService jobService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void getPublicJobsWithoutTokenReturns200() throws Exception {
        PageResponse<JobResponse> page = new PageResponse<>(List.of(sampleResponse(JobStatus.OPEN)), 0, 10, 1, 1);
        when(jobService.searchPublicJobs(null, null, null, null, 0, 10, "createdAt,desc"))
                .thenReturn(page);

        mockMvc.perform(get("/api/jobs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(50L))
                .andExpect(jsonPath("$.content[0].company.name").value("Acme Corp"));
    }

    @Test
    void getPublicJobsWithInvalidTokenTreatedAsAnonymousReturns200() throws Exception {
        PageResponse<JobResponse> page = new PageResponse<>(List.of(sampleResponse(JobStatus.OPEN)), 0, 10, 1, 1);
        when(jobService.searchPublicJobs(null, null, null, null, 0, 10, "createdAt,desc"))
                .thenReturn(page);

        mockMvc.perform(get("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer expired.or.invalid.token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(50L));
    }

    @Test
    void getJobByIdWithInvalidTokenTreatedAsAnonymous() throws Exception {
        when(jobService.getJobById(eq(50L), isNull())).thenReturn(sampleResponse(JobStatus.OPEN));

        mockMvc.perform(get("/api/jobs/50")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer bad.jwt.token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(50L));

        when(jobService.getJobById(eq(51L), isNull())).thenThrow(new NotFoundException("Job not found"));

        mockMvc.perform(get("/api/jobs/51")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer bad.jwt.token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void getPublicJobsWithInvalidEnumQueryParamReturns400ApiError() throws Exception {
        mockMvc.perform(get("/api/jobs")
                        .param("jobType", "INVALID_TYPE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("jobType"));
    }

    @Test
    void getRecruiterJobsWithInvalidTokenStillReturns401() throws Exception {
        mockMvc.perform(get("/api/recruiter/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer bad.jwt.token"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void postJobWithoutTokenReturns401() throws Exception {
        mockMvc.perform(post("/api/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(validRequest())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void postJobAsStudentReturns403() throws Exception {
        String token = tokenForUser(2L, Role.STUDENT);

        mockMvc.perform(post("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(validRequest())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void postJobAsAdminReturns403() throws Exception {
        String token = tokenForUser(1L, Role.ADMIN);

        mockMvc.perform(post("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(validRequest())))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void postJobInvalidBodyReturns400WithFieldErrors() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);

        mockMvc.perform(post("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void postJobInvalidEnumValueReturns400ApiError() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        String body = """
                {
                  "title": "Backend Engineer",
                  "description": "Build scalable REST APIs with Java and Spring.",
                  "jobType": "NOT_A_TYPE",
                  "experienceLevel": "JUNIOR"
                }
                """;

        mockMvc.perform(post("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/jobs"));
    }

    @Test
    void postJobSalaryMaxBelowSalaryMinReturns400() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        JobRequest request = new JobRequest(
                "Backend Engineer",
                "Build scalable REST APIs with Java and Spring.",
                "Bengaluru",
                JobType.FULL_TIME,
                ExperienceLevel.JUNIOR,
                new BigDecimal("200000.00"),
                new BigDecimal("100000.00"),
                null
        );

        mockMvc.perform(post("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void postJobPastDeadlineReturns400WithDeadlineFieldError() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        when(jobService.createJob(eq(10L), any(JobRequest.class)))
                .thenThrow(new BadRequestException(
                        "Validation failed",
                        List.of(new ApiError.FieldError("deadline", "must be today or in the future"))
                ));

        mockMvc.perform(post("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(validRequest())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("deadline"));
    }

    @Test
    void postJobAsRecruiterReturns201() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        when(jobService.createJob(eq(10L), any(JobRequest.class)))
                .thenReturn(sampleResponse(JobStatus.PENDING));

        mockMvc.perform(post("/api/jobs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(validRequest())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(50L))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void putJobAsRecruiterReturns200() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        when(jobService.updateJob(eq(10L), eq(50L), any(JobRequest.class)))
                .thenReturn(sampleResponse(JobStatus.OPEN));

        mockMvc.perform(put("/api/jobs/50")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(validRequest())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(50L))
                .andExpect(jsonPath("$.status").value("OPEN"));
    }

    @Test
    void deleteJobAsRecruiterReturns204() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        doNothing().when(jobService).closeJob(10L, 50L);

        mockMvc.perform(delete("/api/jobs/50")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void getRecruiterJobsAsRecruiterReturns200() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        RecruiterJobResponse recruiterJob = new RecruiterJobResponse(
                50L,
                "Backend Engineer",
                "Build scalable REST APIs with Java and Spring.",
                "Bengaluru",
                JobType.FULL_TIME,
                ExperienceLevel.JUNIOR,
                new BigDecimal("80000.00"),
                new BigDecimal("120000.00"),
                LocalDate.of(2026, 12, 31),
                JobStatus.PENDING,
                null,
                Instant.parse("2026-12-06T06:00:00Z"),
                new JobResponse.CompanySummary(1L, "Acme Corp", "Bengaluru"),
                3L
        );
        PageResponse<RecruiterJobResponse> page = new PageResponse<>(List.of(recruiterJob), 0, 10, 1, 1);
        when(jobService.getRecruiterJobs(10L, JobStatus.PENDING, 0, 10)).thenReturn(page);

        mockMvc.perform(get("/api/recruiter/jobs")
                        .param("status", "PENDING")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(50L))
                .andExpect(jsonPath("$.content[0].status").value("PENDING"))
                .andExpect(jsonPath("$.content[0].applicantCount").value(3));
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
        when(userRepository.findById(id)).thenReturn(Optional.of(user));
        return jwtService.generateToken(user);
    }

    private JobRequest validRequest() {
        return new JobRequest(
                "Backend Engineer",
                "Build scalable REST APIs with Java and Spring.",
                "Bengaluru",
                JobType.FULL_TIME,
                ExperienceLevel.JUNIOR,
                new BigDecimal("80000.00"),
                new BigDecimal("120000.00"),
                LocalDate.of(2026, 12, 31)
        );
    }

    private JobResponse sampleResponse(JobStatus status) {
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
                null,
                Instant.parse("2026-12-06T06:00:00Z"),
                new JobResponse.CompanySummary(1L, "Acme Corp", "Bengaluru")
        );
    }
}
