package com.jobportal.file;

import com.jobportal.common.BadGatewayException;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.GlobalExceptionHandler;
import com.jobportal.common.NotFoundException;
import com.jobportal.common.ServiceUnavailableException;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc slice tests for resume upload and signed-url endpoints without network or database calls.
 */
@WebMvcTest(
        controllers = FileController.class,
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
class FileControllerTest {

    private static final String OBJECT_URL =
            "https://proj.supabase.co/storage/v1/object/resumes/7/11111111-1111-1111-1111-111111111111.pdf";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private FileService fileService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void uploadResumeAsStudentReturns201() throws Exception {
        String token = tokenForUser(7L, Role.STUDENT);
        doReturn(new ResumeUploadResponse(OBJECT_URL))
                .when(fileService).uploadResume(eq(7L), any());

        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, "%PDF-1.4\nok".getBytes()
        );

        mockMvc.perform(multipart("/api/files/resume")
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.url").value(OBJECT_URL));
    }

    @Test
    void uploadResumeAsRecruiterOrAdminReturns403() throws Exception {
        String recruiterToken = tokenForUser(10L, Role.RECRUITER);
        String adminToken = tokenForUser(1L, Role.ADMIN);
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, "%PDF-1.4\nok".getBytes()
        );

        mockMvc.perform(multipart("/api/files/resume")
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + recruiterToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        mockMvc.perform(multipart("/api/files/resume")
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void uploadResumeWithoutTokenReturns401() throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, "%PDF-1.4\nok".getBytes()
        );

        mockMvc.perform(multipart("/api/files/resume").file(file))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void uploadResumeOversizeReturns413ApiError() throws Exception {
        String token = tokenForUser(7L, Role.STUDENT);
        doThrow(new MaxUploadSizeExceededException(5L * 1024 * 1024))
                .when(fileService).uploadResume(eq(7L), any());

        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.pdf", MediaType.APPLICATION_PDF_VALUE, "%PDF-1.4\nok".getBytes()
        );

        mockMvc.perform(multipart("/api/files/resume")
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().is(413))
                .andExpect(jsonPath("$.status").value(413))
                .andExpect(jsonPath("$.path").value("/api/files/resume"));
    }

    @Test
    void uploadResumeWrongTypeReturns400ApiError() throws Exception {
        String token = tokenForUser(7L, Role.STUDENT);
        doThrow(new BadRequestException("Resume content type must be application/pdf"))
                .when(fileService).uploadResume(eq(7L), any());

        MockMultipartFile file = new MockMultipartFile(
                "file", "resume.txt", MediaType.TEXT_PLAIN_VALUE, "hello".getBytes()
        );

        mockMvc.perform(multipart("/api/files/resume")
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/files/resume"));
    }

    @Test
    void getSignedUrlReturns200AndHandlesErrorStatuses() throws Exception {
        String token = tokenForUser(7L, Role.STUDENT);
        doReturn(new SignedUrlResponse("https://proj.supabase.co/storage/v1/object/sign/resumes/7/x.pdf?token=t", 300))
                .when(fileService).createSignedUrl(any(), eq(OBJECT_URL));

        mockMvc.perform(get("/api/files/resume/signed-url")
                        .param("url", OBJECT_URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresIn").value(300))
                .andExpect(jsonPath("$.signedUrl").exists());

        mockMvc.perform(get("/api/files/resume/signed-url")
                        .param("url", OBJECT_URL))
                .andExpect(status().isUnauthorized());

        doThrow(new NotFoundException("Resume not found"))
                .when(fileService).createSignedUrl(any(), eq(OBJECT_URL));
        mockMvc.perform(get("/api/files/resume/signed-url")
                        .param("url", OBJECT_URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound());

        doThrow(new ServiceUnavailableException("File storage is not configured"))
                .when(fileService).createSignedUrl(any(), eq(OBJECT_URL));
        mockMvc.perform(get("/api/files/resume/signed-url")
                        .param("url", OBJECT_URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503));

        doThrow(new BadGatewayException("Storage service unavailable"))
                .when(fileService).createSignedUrl(any(), eq(OBJECT_URL));
        mockMvc.perform(get("/api/files/resume/signed-url")
                        .param("url", OBJECT_URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.status").value(502));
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
