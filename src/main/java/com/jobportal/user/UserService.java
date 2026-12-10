package com.jobportal.user;

import com.jobportal.common.ApiError;
import com.jobportal.common.BadRequestException;
import com.jobportal.common.NotFoundException;
import com.jobportal.file.ResumeUrlParser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Service handling authenticated user profile retrieval and updates.
 */
@Service
public class UserService {

    private final UserRepository userRepository;
    private final ResumeUrlParser resumeUrlParser;

    public UserService(UserRepository userRepository, ResumeUrlParser resumeUrlParser) {
        this.userRepository = userRepository;
        this.resumeUrlParser = resumeUrlParser;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getCurrentProfile(Long userId) {
        User user = findUserOrThrow(userId);
        return UserProfileResponse.from(user);
    }

    @Transactional
    public UserProfileResponse updateCurrentProfile(Long userId, UpdateProfileRequest request) {
        User user = findUserOrThrow(userId);
        if (request.resumeUrl() != null && !resumeUrlParser.isOwnedResumeUrl(request.resumeUrl(), userId)) {
            throw new BadRequestException(
                    "Validation failed",
                    List.of(new ApiError.FieldError("resumeUrl", "must match your uploaded resume URL"))
            );
        }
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
