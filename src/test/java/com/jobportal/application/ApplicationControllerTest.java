package com.jobportal.application;

import com.jobportal.common.ConflictException;
import com.jobportal.common.GlobalExceptionHandler;
import com.jobportal.common.PageResponse;
import com.jobportal.config.CorsConfig;
import com.jobportal.config.SecurityConfig;
import com.jobportal.job.JobStatus;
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

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc slice tests for application endpoints, role rules, and validation without a live database.
 */
@WebMvcTest(
        controllers = ApplicationController.class,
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
class ApplicationControllerTest {

    private static final Instant APPLIED_AT = Instant.parse("2026-12-10T06:00:00Z");
    private static final String RESUME_URL =
            "https://proj.supabase.co/storage/v1/object/resumes/20/11111111-1111-1111-1111-111111111111.pdf";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private ApplicationService applicationService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void applyToJobAuthRoleAndSuccessChecks() throws Exception {
        mockMvc.perform(post("/api/jobs/50/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());

        String recruiterToken = tokenForUser(10L, Role.RECRUITER);
        String adminToken = tokenForUser(1L, Role.ADMIN);
        mockMvc.perform(post("/api/jobs/50/apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/jobs/50/apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        String studentToken = tokenForUser(20L, Role.STUDENT);
        ApplicationResponse response = new ApplicationResponse(
                100L,
                ApplicationStatus.APPLIED,
                APPLIED_AT,
                "Excited to apply",
                RESUME_URL,
                new ApplicationResponse.JobSummary(50L, "Backend Engineer", "Acme Corp")
        );
        doReturn(response).when(applicationService).applyToJob(eq(20L), eq(50L), any());

        mockMvc.perform(post("/api/jobs/50/apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new ApplyRequest(null, "Excited to apply"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.applicationId").value(100L))
                .andExpect(jsonPath("$.status").value("APPLIED"))
                .andExpect(jsonPath("$.job.companyName").value("Acme Corp"));
    }

    @Test
    void applyWithOversizeCoverNoteReturns400() throws Exception {
        String studentToken = tokenForUser(20L, Role.STUDENT);
        String longNote = "a".repeat(2001);

        mockMvc.perform(post("/api/jobs/50/apply")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(new ApplyRequest(null, longNote))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("coverNote"));
    }

    @Test
    void getMyApplicationsAuthRoleAndSuccessChecks() throws Exception {
        mockMvc.perform(get("/api/applications/me"))
                .andExpect(status().isUnauthorized());

        String recruiterToken = tokenForUser(10L, Role.RECRUITER);
        String adminToken = tokenForUser(1L, Role.ADMIN);
        mockMvc.perform(get("/api/applications/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/applications/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        String studentToken = tokenForUser(20L, Role.STUDENT);
        MyApplicationResponse item = new MyApplicationResponse(
                100L,
                ApplicationStatus.APPLIED,
                APPLIED_AT,
                null,
                RESUME_URL,
                new MyApplicationResponse.JobSummary(50L, "Backend Engineer", "Acme Corp", JobStatus.OPEN)
        );
        doReturn(new PageResponse<>(List.of(item), 0, 10, 1, 1))
                .when(applicationService).getMyApplications(20L, 0, 10);

        mockMvc.perform(get("/api/applications/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].applicationId").value(100L))
                .andExpect(jsonPath("$.content[0].job.status").value("OPEN"));
    }

    @Test
    void getJobApplicantsAuthRoleValidationAndSuccessChecks() throws Exception {
        mockMvc.perform(get("/api/recruiter/jobs/50/applicants"))
                .andExpect(status().isUnauthorized());

        String studentToken = tokenForUser(20L, Role.STUDENT);
        String adminToken = tokenForUser(1L, Role.ADMIN);
        mockMvc.perform(get("/api/recruiter/jobs/50/applicants")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/recruiter/jobs/50/applicants")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isForbidden());

        String recruiterToken = tokenForUser(10L, Role.RECRUITER);
        mockMvc.perform(get("/api/recruiter/jobs/50/applicants")
                        .param("status", "UNKNOWN")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("status"));

        ApplicantResponse item = new ApplicantResponse(
                100L,
                ApplicationStatus.APPLIED,
                APPLIED_AT,
                "Hi",
                RESUME_URL,
                new ApplicantResponse.StudentSummary(20L, "Alice", "alice@example.com")
        );
        doReturn(new PageResponse<>(List.of(item), 0, 10, 1, 1))
                .when(applicationService).getJobApplicants(10L, 50L, ApplicationStatus.APPLIED, 0, 10);

        mockMvc.perform(get("/api/recruiter/jobs/50/applicants")
                        .param("status", "APPLIED")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].applicationId").value(100L))
                .andExpect(jsonPath("$.content[0].student.email").value("alice@example.com"))
                .andExpect(jsonPath("$.content[0].student.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.content[0].student.role").doesNotExist());
    }

    @Test
    void patchApplicationStatusAuthRoleValidationAndSuccessChecks() throws Exception {
        mockMvc.perform(patch("/api/applications/100/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isUnauthorized());

        String studentToken = tokenForUser(20L, Role.STUDENT);
        String adminToken = tokenForUser(1L, Role.ADMIN);
        mockMvc.perform(patch("/api/applications/100/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + studentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/applications/100/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isForbidden());

        String recruiterToken = tokenForUser(10L, Role.RECRUITER);
        mockMvc.perform(patch("/api/applications/100/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("status"));

        mockMvc.perform(patch("/api/applications/100/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"INVALID\"}"))
                .andExpect(status().isBadRequest());

        doThrow(new ConflictException("Illegal status transition"))
                .when(applicationService).updateApplicationStatus(10L, 100L, ApplicationStatus.HIRED);
        mockMvc.perform(patch("/api/applications/100/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"HIRED\"}"))
                .andExpect(status().isConflict());

        ApplicantResponse updated = new ApplicantResponse(
                100L,
                ApplicationStatus.SHORTLISTED,
                APPLIED_AT,
                "Hi",
                RESUME_URL,
                new ApplicantResponse.StudentSummary(20L, "Alice", "alice@example.com")
        );
        doReturn(updated).when(applicationService).updateApplicationStatus(10L, 100L, ApplicationStatus.SHORTLISTED);

        mockMvc.perform(patch("/api/applications/100/status")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SHORTLISTED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationId").value(100L))
                .andExpect(jsonPath("$.status").value("SHORTLISTED"));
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
}
