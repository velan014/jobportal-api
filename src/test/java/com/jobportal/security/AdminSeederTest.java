package com.jobportal.security;

import com.jobportal.user.Role;
import com.jobportal.user.User;
import com.jobportal.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * Unit tests for {@link AdminSeeder} password policy and profile behavior without a live database.
 */
@ExtendWith(MockitoExtension.class)
class AdminSeederTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void skipsSeedingInProdWhenPasswordShorterThan12Characters() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        AdminSeeder seeder = new AdminSeeder(
                userRepository, passwordEncoder, prodEnv, "admin@jobportal.local", "ShortPass11"
        );

        seeder.run(new DefaultApplicationArguments());

        verify(userRepository, never()).save(any());
        verify(userRepository, never()).existsByRole(any());
    }

    @Test
    void seedsAdminInProdWhenPasswordIsAtLeast12Characters() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        doReturn(false).when(userRepository).existsByRole(Role.ADMIN);
        doReturn(false).when(userRepository).existsByEmail("admin@jobportal.local");
        doReturn("$2a$10$encoded").when(passwordEncoder).encode("StrongAdmin12");

        AdminSeeder seeder = new AdminSeeder(
                userRepository, passwordEncoder, prodEnv, "  ADMIN@jobportal.local ", "StrongAdmin12"
        );

        seeder.run(new DefaultApplicationArguments());

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getEmail()).isEqualTo("admin@jobportal.local");
        assertThat(captor.getValue().getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void allowsShorterNonBlankPasswordInDevProfile() {
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");
        doReturn(false).when(userRepository).existsByRole(Role.ADMIN);
        doReturn(false).when(userRepository).existsByEmail("admin@jobportal.local");
        doReturn("$2a$10$encoded").when(passwordEncoder).encode("DevPass1");

        AdminSeeder seeder = new AdminSeeder(
                userRepository, passwordEncoder, devEnv, "admin@jobportal.local", "DevPass1"
        );

        seeder.run(new DefaultApplicationArguments());

        verify(userRepository).save(any(User.class));
    }
}
