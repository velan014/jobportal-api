package com.jobportal.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for {@link CorsConfig} multi-origin parsing and profile validation rules.
 */
class CorsConfigTest {

    @Test
    void parsesCommaSeparatedOriginsAndTrimsWhitespace() {
        MockEnvironment env = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        env.setActiveProfiles("prod");

        CorsConfig config = new CorsConfig(" https://jobportal.vercel.app , http://localhost:5173 , ", env);

        assertThat(config.getAllowedOrigins())
                .containsExactly("https://jobportal.vercel.app", "http://localhost:5173");
    }

    @Test
    void defaultsToLocalhostInDevWhenUnsetOrBlank() {
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");

        CorsConfig config = new CorsConfig("   ", devEnv);

        assertThat(config.getAllowedOrigins()).containsExactly("http://localhost:5173");
    }

    @Test
    void failsInProdWhenUnsetOrBlank() {
        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");

        assertThatThrownBy(() -> new CorsConfig("", prodEnv))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("CORS_ALLOWED_ORIGIN");
    }

    @Test
    void rejectsWildcardOriginWithCredentials() {
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");

        assertThatThrownBy(() -> new CorsConfig("*", devEnv))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Wildcard");

        assertThatThrownBy(() -> new CorsConfig("https://jobportal.vercel.app, *", devEnv))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Wildcard");
    }

    @Test
    void rejectsOriginsNotStartingWithHttpOrHttps() {
        MockEnvironment devEnv = new MockEnvironment();
        devEnv.setActiveProfiles("dev");

        assertThatThrownBy(() -> new CorsConfig("ftp://jobportal.example.com", devEnv))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CorsConfig("jobportal.vercel.app", devEnv))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new CorsConfig("https://", devEnv))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
