package com.jobportal.auth;

import com.jobportal.user.Role;
import com.jobportal.user.User;

/**
 * Response DTO returned upon successful login, containing the Bearer JWT and user summary.
 */
public record LoginResponse(
        String token,
        String tokenType,
        long expiresIn,
        UserSummary user
) {

    /**
     * Minimal authenticated user summary embedded in {@link LoginResponse}.
     */
    public record UserSummary(Long id, String name, Role role) {
    }

    public static LoginResponse of(String token, long expiresIn, User user) {
        return new LoginResponse(
                token,
                "Bearer",
                expiresIn,
                new UserSummary(user.getId(), user.getName(), user.getRole())
        );
    }
}
