package com.jobportal.file;

import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates and parses stable Supabase resume object URLs against the configured bucket prefix.
 */
@Component
public class ResumeUrlParser {

    private static final Pattern OBJECT_PATH_PATTERN = Pattern.compile(
            "^([0-9]+)/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}\\.pdf)$"
    );

    private final StorageProperties properties;

    public ResumeUrlParser(StorageProperties properties) {
        this.properties = properties;
    }

    public String buildObjectUrl(String objectPath) {
        return properties.objectBaseUrl() + "/" + objectPath;
    }

    public Optional<ParsedResumeUrl> parse(String url) {
        if (!properties.isUrlConfigured() || url == null || url.isBlank()) {
            return Optional.empty();
        }
        if (containsForbiddenSyntax(url)) {
            return Optional.empty();
        }

        String prefix = properties.objectBaseUrl() + "/";
        if (!url.startsWith(prefix)) {
            return Optional.empty();
        }

        String relativePath = url.substring(prefix.length());
        Matcher matcher = OBJECT_PATH_PATTERN.matcher(relativePath);
        if (!matcher.matches()) {
            return Optional.empty();
        }

        try {
            long ownerId = Long.parseLong(matcher.group(1));
            return Optional.of(new ParsedResumeUrl(ownerId, relativePath));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    public boolean isOwnedResumeUrl(String url, Long userId) {
        return userId != null && parse(url)
                .map(parsed -> parsed.ownerId() == userId)
                .orElse(false);
    }

    private static boolean containsForbiddenSyntax(String url) {
        if (url.contains("..")) {
            return true;
        }
        for (int i = 0; i < url.length(); i++) {
            char ch = url.charAt(i);
            if (ch == '?' || ch == '#' || ch == '%' || ch == '\\' || ch == '@' || Character.isWhitespace(ch)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Parsed components of a validated resume object URL.
     */
    public record ParsedResumeUrl(long ownerId, String objectPath) {
    }
}
