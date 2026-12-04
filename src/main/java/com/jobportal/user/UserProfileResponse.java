package com.jobportal.user;

import java.time.Instant;

/**
 * Response DTO representing the authenticated user's profile.
 */
public record UserProfileResponse(
        Long id,
        String name,
        String email,
        Role role,
        String resumeUrl,
        Instant createdAt
) {

    public static UserProfileResponse from(User user) {
        return new UserProfileResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole(),
                user.getResumeUrl(),
                user.getCreatedAt()
        );
    }
}
