package com.jobportal.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * Configures CORS policy using comma-separated origins from {@code CORS_ALLOWED_ORIGIN}.
 */
@Configuration
public class CorsConfig {

    private static final String DEFAULT_DEV_ORIGIN = "http://localhost:5173";

    private final List<String> allowedOrigins;

    public CorsConfig(
            @Value("${app.cors.allowed-origin:}") String allowedOrigin,
            Environment environment) {
        boolean isProd = environment.acceptsProfiles(Profiles.of("prod"));
        this.allowedOrigins = parseAndValidateOrigins(allowedOrigin, isProd);
    }

    List<String> getAllowedOrigins() {
        return allowedOrigins;
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("*"));
        config.setAllowCredentials(true);
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    private static List<String> parseAndValidateOrigins(String rawOrigins, boolean isProd) {
        List<String> parsed = rawOrigins == null
                ? List.of()
                : Arrays.stream(rawOrigins.split(","))
                        .map(String::trim)
                        .filter(origin -> !origin.isEmpty())
                        .toList();

        if (parsed.isEmpty()) {
            if (isProd) {
                throw new IllegalStateException("CORS_ALLOWED_ORIGIN must be set in the prod profile");
            }
            return List.of(DEFAULT_DEV_ORIGIN);
        }

        for (String origin : parsed) {
            if ("*".equals(origin)) {
                throw new IllegalArgumentException(
                        "Wildcard '*' origin is not allowed when allowCredentials is enabled"
                );
            }
            if (!isHttpOrHttpsOrigin(origin)) {
                throw new IllegalArgumentException(
                        "CORS origin must start with http:// or https://: " + origin
                );
            }
        }
        return parsed;
    }

    private static boolean isHttpOrHttpsOrigin(String origin) {
        if (origin.startsWith("http://")) {
            return origin.length() > "http://".length();
        }
        if (origin.startsWith("https://")) {
            return origin.length() > "https://".length();
        }
        return false;
    }
}
