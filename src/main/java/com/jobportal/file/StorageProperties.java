package com.jobportal.file;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuration properties for Supabase Storage integration.
 */
@ConfigurationProperties(prefix = "app.storage")
public record StorageProperties(
        String supabaseUrl,
        String serviceKey,
        String resumeBucket
) {

    public StorageProperties {
        supabaseUrl = supabaseUrl == null ? "" : stripTrailingSlashes(supabaseUrl.trim());
        serviceKey = serviceKey == null ? "" : serviceKey.trim();
        resumeBucket = (resumeBucket == null || resumeBucket.isBlank()) ? "resumes" : resumeBucket.trim();
    }

    public boolean isConfigured() {
        return !supabaseUrl.isBlank() && !serviceKey.isBlank();
    }

    public boolean isUrlConfigured() {
        return !supabaseUrl.isBlank();
    }

    public String normalizedSupabaseUrl() {
        return supabaseUrl;
    }

    public String objectBaseUrl() {
        return supabaseUrl + "/storage/v1/object/" + resumeBucket;
    }

    private static String stripTrailingSlashes(String value) {
        int end = value.length();
        while (end > 0 && value.charAt(end - 1) == '/') {
            end--;
        }
        return value.substring(0, end);
    }
}
