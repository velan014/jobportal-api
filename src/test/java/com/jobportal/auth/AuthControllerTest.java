package com.jobportal.auth;

import com.jobportal.common.ApiError;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.ConflictException;
import com.jobportal.common.ForbiddenException;
import com.jobportal.common.GlobalExceptionHandler;
import com.jobportal.config.CorsConfig;
import com.jobportal.config.SecurityConfig;
import com.jobportal.security.CustomUserDetailsService;
import com.jobportal.security.JwtAuthFilter;
import com.jobportal.security.JwtService;
import com.jobportal.security.RestAccessDeniedHandler;
import com.jobportal.security.RestAuthenticationEntryPoint;
import com.jobportal.user.Role;
import com.jobportal.user.UpdateProfileRequest;
import com.jobportal.user.User;
import com.jobportal.user.UserController;
import com.jobportal.user.UserProfileResponse;
import com.jobportal.user.UserRepository;
import com.jobportal.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * MockMvc slice tests for auth endpoints and JWT security filter behavior without a live database.
 */
@WebMvcTest(
        controllers = {AuthController.class, UserController.class},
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
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private AuthService authService;

    @MockitoBean
    private UserService userService;

    @MockitoBean
    private UserRepository userRepository;

    @Test
    void registerReturns201Created() throws Exception {
        RegisterRequest request = new RegisterRequest("Alice", "alice@example.com", "Pass1234", Role.STUDENT);
        when(authService.register(any(RegisterRequest.class)))
                .thenReturn(new RegisterResponse(1L, "Alice", "alice@example.com", Role.STUDENT));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1L))
                .andExpect(jsonPath("$.name").value("Alice"))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    void registerValidationErrorReturns400WithFieldErrors() throws Exception {
        RegisterRequest request = new RegisterRequest("A", "not-an-email", "weak", Role.STUDENT);

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/api/auth/register"))
                .andExpect(jsonPath("$.fieldErrors").isArray());
    }

    @Test
    void registerAdminRoleReturns400ApiError() throws Exception {
        RegisterRequest request = new RegisterRequest("Admin", "admin@example.com", "Pass1234", Role.ADMIN);
        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(new BadRequestException("Public registration is allowed only for STUDENT or RECRUITER"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.path").value("/api/auth/register"));
    }

    @Test
    void registerDuplicateEmailReturns409ApiError() throws Exception {
        RegisterRequest request = new RegisterRequest("Alice", "alice@example.com", "Pass1234", Role.STUDENT);
        when(authService.register(any(RegisterRequest.class)))
                .thenThrow(new ConflictException("Email is already registered"));

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.path").value("/api/auth/register"));
    }

    @Test
    void loginReturns200WithBearerToken() throws Exception {
        LoginRequest request = new LoginRequest("alice@example.com", "Pass1234");
        LoginResponse response = new LoginResponse(
                "dummy.jwt.token",
                "Bearer",
                3600L,
                new LoginResponse.UserSummary(1L, "Alice", Role.STUDENT)
        );
        when(authService.login(any(LoginRequest.class))).thenReturn(response);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("dummy.jwt.token"))
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(3600))
                .andExpect(jsonPath("$.user.id").value(1L))
                .andExpect(jsonPath("$.user.role").value("STUDENT"));
    }

    @Test
    void loginInvalidCredentialsReturns401ApiError() throws Exception {
        LoginRequest request = new LoginRequest("alice@example.com", "WrongPass1");
        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new BadCredentialsException("Invalid email or password"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andExpect(jsonPath("$.path").value("/api/auth/login"));
    }

    @Test
    void loginBlockedUserReturns403ApiError() throws Exception {
        LoginRequest request = new LoginRequest("blocked@example.com", "Pass1234");
        when(authService.login(any(LoginRequest.class)))
                .thenThrow(new ForbiddenException("Account is blocked"));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.path").value("/api/auth/login"));
    }

    @Test
    void protectedEndpointWithoutTokenReturns401ApiError() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.path").value("/api/users/me"))
                .andExpect(jsonPath("$.timestamp").exists());
    }

    @Test
    void protectedEndpointWithInvalidTokenReturns401ApiError() throws Exception {
        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not.a.valid.jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Invalid or expired token"))
                .andExpect(jsonPath("$.path").value("/api/users/me"));
    }

    @Test
    void protectedEndpointWithDeletedUserTokenReturns401ApiError() throws Exception {
        User ghost = User.builder()
                .id(99L)
                .name("Ghost")
                .email("ghost@example.com")
                .passwordHash("hash")
                .role(Role.STUDENT)
                .blocked(false)
                .build();
        String token = jwtService.generateToken(ghost);
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.path").value("/api/users/me"));
    }

    @Test
    void protectedEndpointWithBlockedUserTokenReturns403ApiError() throws Exception {
        User blocked = User.builder()
                .id(5L)
                .name("Blocked")
                .email("blocked@example.com")
                .passwordHash("hash")
                .role(Role.STUDENT)
                .blocked(true)
                .build();
        String token = jwtService.generateToken(blocked);
        when(userRepository.findById(5L)).thenReturn(Optional.of(blocked));

        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.path").value("/api/users/me"));
    }

    @Test
    void protectedEndpointWithValidTokenReturns200Profile() throws Exception {
        User active = User.builder()
                .id(7L)
                .name("Alice")
                .email("alice@example.com")
                .passwordHash("hash")
                .role(Role.STUDENT)
                .blocked(false)
                .createdAt(Instant.parse("2026-12-01T10:00:00Z"))
                .build();
        String token = jwtService.generateToken(active);
        when(userRepository.findById(7L)).thenReturn(Optional.of(active));
        when(userService.getCurrentProfile(7L))
                .thenReturn(UserProfileResponse.from(active));

        mockMvc.perform(get("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7L))
                .andExpect(jsonPath("$.email").value("alice@example.com"))
                .andExpect(jsonPath("$.role").value("STUDENT"));
    }

    @Test
    void updateProfileRejectsNonHttpsResumeUrlWith400() throws Exception {
        User active = User.builder()
                .id(7L)
                .name("Alice")
                .email("alice@example.com")
                .passwordHash("hash")
                .role(Role.STUDENT)
                .blocked(false)
                .build();
        String token = jwtService.generateToken(active);
        when(userRepository.findById(7L)).thenReturn(Optional.of(active));

        UpdateProfileRequest request = new UpdateProfileRequest("Alice Updated", "http://example.com/resume.pdf");

        mockMvc.perform(put("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("resumeUrl"));
    }

    @Test
    void updateProfileWithValidTokenReturns200() throws Exception {
        String ownResumeUrl = "https://proj.supabase.co/storage/v1/object/resumes/7/11111111-1111-1111-1111-111111111111.pdf";
        User updated = User.builder()
                .id(7L)
                .name("Alice Updated")
                .email("alice@example.com")
                .passwordHash("hash")
                .role(Role.STUDENT)
                .resumeUrl(ownResumeUrl)
                .blocked(false)
                .createdAt(Instant.parse("2026-12-01T10:00:00Z"))
                .build();
        String token = jwtService.generateToken(updated);
        when(userRepository.findById(7L)).thenReturn(Optional.of(updated));
        when(userService.updateCurrentProfile(eq(7L), any(UpdateProfileRequest.class)))
                .thenReturn(UserProfileResponse.from(updated));

        UpdateProfileRequest request = new UpdateProfileRequest("Alice Updated", ownResumeUrl);

        mockMvc.perform(put("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Alice Updated"))
                .andExpect(jsonPath("$.resumeUrl").value(ownResumeUrl));
    }

    @Test
    void updateProfileRejectsForeignResumeUrlWith400FieldError() throws Exception {
        User active = User.builder()
                .id(7L)
                .name("Alice")
                .email("alice@example.com")
                .passwordHash("hash")
                .role(Role.STUDENT)
                .blocked(false)
                .build();
        String token = jwtService.generateToken(active);
        when(userRepository.findById(7L)).thenReturn(Optional.of(active));
        when(userService.updateCurrentProfile(eq(7L), any(UpdateProfileRequest.class)))
                .thenThrow(new BadRequestException(
                        "Validation failed",
                        List.of(new ApiError.FieldError("resumeUrl", "must match your uploaded resume URL"))
                ));

        UpdateProfileRequest request = new UpdateProfileRequest(
                "Alice Updated",
                "https://proj.supabase.co/storage/v1/object/resumes/99/11111111-1111-1111-1111-111111111111.pdf"
        );

        mockMvc.perform(put("/api/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(jsonMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("resumeUrl"));
    }
}
