package com.jobportal.user;

import com.jobportal.common.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Service handling authenticated user profile retrieval and updates.
 */
@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentProfile(Long userId) {
        User user = findUserOrThrow(userId);
        return UserProfileResponse.from(user);
    }

    @Transactional
    public UserProfileResponse updateCurrentProfile(Long userId, UpdateProfileRequest request) {
        User user = findUserOrThrow(userId);
        user.setName(request.name().trim());
        user.setResumeUrl(request.resumeUrl());
        User saved = userRepository.save(user);
        return UserProfileResponse.from(saved);
    }

    private User findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found"));
    }
}
