package com.jobportal;

import com.jobportal.application.ApplicationRepository;
import com.jobportal.company.CompanyRepository;
import com.jobportal.file.StorageClient;
import com.jobportal.job.JobRepository;
import com.jobportal.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Smoke test verifying the Spring application context loads cleanly without a live database.
 */
@SpringBootTest(properties = {
        "spring.autoconfigure.exclude="
                + "org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration,"
                + "org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration,"
                + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration",
        "app.cors.allowed-origin=http://localhost:5173",
        "app.jwt.secret=test-only-dummy-jwt-secret-key-at-least-32-bytes-long",
        "app.jwt.expiry-seconds=3600"
})
class JobPortalApplicationTests {

    @MockitoBean
    private UserRepository userRepository;

    @MockitoBean
    private CompanyRepository companyRepository;

    @MockitoBean
    private JobRepository jobRepository;

    @MockitoBean
    private StorageClient storageClient;

    @MockitoBean
    private ApplicationRepository applicationRepository;

    @Test
    void contextLoads() {
    }
}
