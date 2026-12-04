package com.jobportal.auth;

import com.jobportal.common.BadRequestException;
import com.jobportal.common.ConflictException;
import com.jobportal.common.ForbiddenException;
import com.jobportal.security.JwtService;
import com.jobportal.user.Role;
import com.jobportal.user.User;
import com.jobportal.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AuthService} using Mockito mocks (no live database).
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private JwtService jwtService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, jwtService);
    }

    @Test
    void registerSuccessNormalizesEmailAndHashesPassword() {
        RegisterRequest request = new RegisterRequest(
                "  Alice Student  ",
                "  Alice@Example.COM ",
                "Pass1234",
                Role.STUDENT
        );
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Pass1234")).thenReturn("$2a$10$hashed");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(1L);
            return user;
        });

        RegisterResponse response = authService.register(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Alice Student");
        assertThat(response.email()).isEqualTo("alice@example.com");
        assertThat(response.role()).isEqualTo(Role.STUDENT);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("alice@example.com");
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("$2a$10$hashed");
    }

    @Test
    void registerDuplicateEmailThrowsConflict() {
        RegisterRequest request = new RegisterRequest("Alice", "Alice@Example.com", "Pass1234", Role.STUDENT);
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void registerAdminRoleRefusedWithBadRequest() {
        RegisterRequest request = new RegisterRequest("Admin", "admin@example.com", "Pass1234", Role.ADMIN);

        assertThatThrownBy(() -> authService.register(request))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void loginUnknownEmailAndWrongPasswordReturnSameGenericMessage() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        User user = User.builder()
                .id(2L)
                .name("Bob")
                .email("bob@example.com")
                .passwordHash("$2a$10$hashed")
                .role(Role.RECRUITER)
                .blocked(false)
                .build();
        when(userRepository.findByEmail("bob@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("WrongPass1", "$2a$10$hashed")).thenReturn(false);

        Throwable unknownEmailError = catchThrowable(
                () -> authService.login(new LoginRequest("  MISSING@example.com ", "Pass1234"))
        );
        Throwable wrongPasswordError = catchThrowable(
                () -> authService.login(new LoginRequest("  BOB@example.com ", "WrongPass1"))
        );

        assertThat(unknownEmailError).isInstanceOf(BadCredentialsException.class);
        assertThat(wrongPasswordError).isInstanceOf(BadCredentialsException.class);
        assertThat(unknownEmailError.getMessage()).isEqualTo(wrongPasswordError.getMessage());
    }

    @Test
    void loginBlockedUserThrowsForbidden() {
        User blockedUser = User.builder()
                .id(3L)
                .name("Blocked User")
                .email("blocked@example.com")
                .passwordHash("$2a$10$hashed")
                .role(Role.STUDENT)
                .blocked(true)
                .build();
        when(userRepository.findByEmail("blocked@example.com")).thenReturn(Optional.of(blockedUser));
        when(passwordEncoder.matches("Pass1234", "$2a$10$hashed")).thenReturn(true);

        assertThatThrownBy(() -> authService.login(new LoginRequest("blocked@example.com", "Pass1234")))
                .isInstanceOf(ForbiddenException.class);
    }

    @Test
    void loginSuccessReturnsBearerTokenAndSummary() {
        User user = User.builder()
                .id(4L)
                .name("Recruiter")
                .email("recruiter@example.com")
                .passwordHash("$2a$10$hashed")
                .role(Role.RECRUITER)
                .blocked(false)
                .build();
        when(userRepository.findByEmail("recruiter@example.com")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("Pass1234", "$2a$10$hashed")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("dummy.jwt.token");
        when(jwtService.getExpirySeconds()).thenReturn(86400L);

        LoginResponse response = authService.login(new LoginRequest(" RECRUITER@example.com ", "Pass1234"));

        assertThat(response.token()).isEqualTo("dummy.jwt.token");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(86400L);
        assertThat(response.user().id()).isEqualTo(4L);
        assertThat(response.user().name()).isEqualTo("Recruiter");
        assertThat(response.user().role()).isEqualTo(Role.RECRUITER);
    }

    private Throwable catchThrowable(org.assertj.core.api.ThrowableAssert.ThrowingCallable callable) {
        try {
            callable.call();
            return null;
        } catch (Throwable t) {
            return t;
        }
    }
}
