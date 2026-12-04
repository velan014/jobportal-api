package com.jobportal.auth;

import com.jobportal.user.Role;
import com.jobportal.user.User;

/**
 * Response DTO returned after successful user registration.
 */
public record RegisterResponse(
        Long id,
        String name,
        String email,
        Role role
) {

    public static RegisterResponse from(User user) {
        return new RegisterResponse(
                user.getId(),
                user.getName(),
                user.getEmail(),
                user.getRole()
        );
    }
}
