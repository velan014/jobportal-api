package com.jobportal.company;

import com.jobportal.common.ConflictException;
import com.jobportal.common.GlobalExceptionHandler;
import com.jobportal.common.NotFoundException;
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

import java.time.Instant;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc slice tests for company profile endpoints and role security without a live database.
 */
@WebMvcTest(
        controllers = CompanyController.class,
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
class CompanyControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private CompanyService companyService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void getMyCompanyWithoutTokenReturns401ApiError() throws Exception {
        mockMvc.perform(get("/api/companies/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/api/companies/me"));
    }

    @Test
    void getMyCompanyAsStudentReturns403ApiError() throws Exception {
        String token = tokenForUser(2L, Role.STUDENT);

        mockMvc.perform(get("/api/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.path").value("/api/companies/me"));
    }

    @Test
    void getMyCompanyAsAdminReturns403ApiError() throws Exception {
        String token = tokenForUser(1L, Role.ADMIN);

        mockMvc.perform(get("/api/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.path").value("/api/companies/me"));
    }

    @Test
    void getMyCompanyWhenMissingReturns404ApiError() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        when(companyService.getMyCompany(10L))
                .thenThrow(new NotFoundException("Company profile not found"));

        mockMvc.perform(get("/api/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.message").value("Company profile not found"))
                .andExpect(jsonPath("$.path").value("/api/companies/me"));
    }

    @Test
    void getMyCompanyAsRecruiterReturns200WithOnlyCompanyFields() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        Instant createdAt = Instant.parse("2026-12-01T10:00:00Z");
        when(companyService.getMyCompany(10L)).thenReturn(
                new CompanyResponse(42L, "Acme Corp", "https://acme.example.com", "Tech", "Austin, TX", createdAt)
        );

        mockMvc.perform(get("/api/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(42L))
                .andExpect(jsonPath("$.name").value("Acme Corp"))
                .andExpect(jsonPath("$.website").value("https://acme.example.com"))
                .andExpect(jsonPath("$.description").value("Tech"))
                .andExpect(jsonPath("$.location").value("Austin, TX"))
                .andExpect(jsonPath("$.createdAt").value("2026-12-01T10:00:00Z"))
                .andExpect(jsonPath("$.recruiter").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void putMyCompanyWithoutTokenReturns401ApiError() throws Exception {
        CompanyRequest request = new CompanyRequest("Acme Corp", null, null, null);

        mockMvc.perform(put("/api/companies/me")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/companies/me"));
    }

    @Test
    void putMyCompanyAsStudentReturns403ApiError() throws Exception {
        String token = tokenForUser(2L, Role.STUDENT);
        CompanyRequest request = new CompanyRequest("Acme Corp", null, null, null);

        mockMvc.perform(put("/api/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.path").value("/api/companies/me"));
    }

    @Test
    void putMyCompanyFirstTimeReturns201Created() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        Instant createdAt = Instant.parse("2026-12-06T05:00:00Z");
        CompanyResponse response = new CompanyResponse(
                100L, "Acme Corp", "http://acme.example.com", "Hiring", "Remote", createdAt
        );
        when(companyService.upsertMyCompany(eq(10L), any(CompanyRequest.class)))
                .thenReturn(new CompanyService.CompanyUpsertResult(response, true));

        CompanyRequest request = new CompanyRequest("  Acme Corp ", " http://acme.example.com ", " Hiring ", " Remote ");

        mockMvc.perform(put("/api/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(100L))
                .andExpect(jsonPath("$.name").value("Acme Corp"))
                .andExpect(jsonPath("$.website").value("http://acme.example.com"))
                .andExpect(jsonPath("$.createdAt").value("2026-12-06T05:00:00Z"));
    }

    @Test
    void putMyCompanyUpdateReturns200Ok() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        Instant createdAt = Instant.parse("2026-12-01T10:00:00Z");
        CompanyResponse response = new CompanyResponse(
                100L, "Acme Updated", null, null, "Boston, MA", createdAt
        );
        when(companyService.upsertMyCompany(eq(10L), any(CompanyRequest.class)))
                .thenReturn(new CompanyService.CompanyUpsertResult(response, false));

        CompanyRequest request = new CompanyRequest("Acme Updated", "   ", "   ", "Boston, MA");

        mockMvc.perform(put("/api/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(100L))
                .andExpect(jsonPath("$.name").value("Acme Updated"))
                .andExpect(jsonPath("$.website").doesNotExist())
                .andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.location").value("Boston, MA"));
    }

    @Test
    void putMyCompanyWithMissingNameReturns400FieldError() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);

        mockMvc.perform(put("/api/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/api/companies/me"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("name"));
    }

    @Test
    void putMyCompanyWithInvalidFieldsReturns400FieldErrors() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        CompanyRequest request = new CompanyRequest("A", "ftp://acme.example.com", null, null);

        mockMvc.perform(put("/api/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void putMyCompanyConflictReturns409ApiError() throws Exception {
        String token = tokenForUser(10L, Role.RECRUITER);
        when(companyService.upsertMyCompany(eq(10L), any(CompanyRequest.class)))
                .thenThrow(new ConflictException("Company profile already exists"));

        CompanyRequest request = new CompanyRequest("Acme Corp", null, null, null);

        mockMvc.perform(put("/api/companies/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message").value("Company profile already exists"))
                .andExpect(jsonPath("$.path").value("/api/companies/me"));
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
}
