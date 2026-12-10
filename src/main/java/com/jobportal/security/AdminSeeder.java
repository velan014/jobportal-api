package com.jobportal.security;

import com.jobportal.user.Role;
import com.jobportal.user.User;
import com.jobportal.user.UserRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * Seeds a single {@link Role#ADMIN} user at startup from environment variables if none exists.
 */
@Slf4j
@Component
public class AdminSeeder implements ApplicationRunner {

    private static final int PROD_MIN_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Environment environment;
    private final String adminEmail;
    private final String adminPassword;

    public AdminSeeder(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            Environment environment,
            @Value("${app.admin-seed.email:}") String adminEmail,
            @Value("${app.admin-seed.password:}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.environment = environment;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank() || adminPassword == null || adminPassword.isBlank()) {
            return;
        }
        if (environment.acceptsProfiles(Profiles.of("prod"))
                && adminPassword.length() < PROD_MIN_PASSWORD_LENGTH) {
            log.warn("Skipping initial ADMIN seed in prod profile: ADMIN_SEED_PASSWORD must be at least {} characters",
                    PROD_MIN_PASSWORD_LENGTH);
            return;
        }
        if (userRepository.existsByRole(Role.ADMIN)) {
            return;
        }

        String normalizedEmail = adminEmail.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(normalizedEmail)) {
            return;
        }

        User admin = User.builder()
                .name("Admin")
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(adminPassword))
                .role(Role.ADMIN)
                .blocked(false)
                .build();
        userRepository.save(admin);
        log.info("Seeded initial ADMIN account");
    }
}
