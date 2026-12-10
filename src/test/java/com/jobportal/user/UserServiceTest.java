package com.jobportal.user;

import com.jobportal.common.BadRequestException;
import com.jobportal.file.ResumeUrlParser;
import com.jobportal.file.StorageProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;

/**
 * Unit tests for {@link UserService} profile updates and {@code resumeUrl} ownership validation.
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    private static final String SUPABASE_URL = "https://proj.supabase.co";
    private static final String VALID_UUID = "11111111-1111-1111-1111-111111111111";

    @Mock
    private UserRepository userRepository;

    private UserService userService;

    @BeforeEach
    void setUp() {
        ResumeUrlParser parser = new ResumeUrlParser(new StorageProperties(SUPABASE_URL, "key", "resumes"));
        userService = new UserService(userRepository, parser);
    }

    @Test
    void updateProfileAcceptsOwnUploadedResumeUrl() {
        User user = user(7L, null);
        doReturn(Optional.of(user)).when(userRepository).findById(7L);
        doReturn(user).when(userRepository).save(any(User.class));

        String ownUrl = SUPABASE_URL + "/storage/v1/object/resumes/7/" + VALID_UUID + ".pdf";
        UserProfileResponse response = userService.updateCurrentProfile(
                7L, new UpdateProfileRequest("  Alice Updated  ", ownUrl)
        );

        assertThat(response.name()).isEqualTo("Alice Updated");
        assertThat(response.resumeUrl()).isEqualTo(ownUrl);
    }

    @Test
    void updateProfileRejectsForeignOrExternalResumeUrlWithFieldError() {
        User user = user(7L, null);
        doReturn(Optional.of(user)).when(userRepository).findById(7L);

        String foreignUrl = SUPABASE_URL + "/storage/v1/object/resumes/8/" + VALID_UUID + ".pdf";
        assertThatThrownBy(() -> userService.updateCurrentProfile(
                7L, new UpdateProfileRequest("Alice", foreignUrl)
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> {
                    BadRequestException bre = (BadRequestException) ex;
                    assertThat(bre.getFieldErrors()).hasSize(1);
                    assertThat(bre.getFieldErrors().getFirst().field()).isEqualTo("resumeUrl");
                });

        assertThatThrownBy(() -> userService.updateCurrentProfile(
                7L, new UpdateProfileRequest("Alice", "https://cdn.example.com/resume.pdf")
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> {
                    BadRequestException bre = (BadRequestException) ex;
                    assertThat(bre.getFieldErrors().getFirst().field()).isEqualTo("resumeUrl");
                });
    }

    @Test
    void updateProfileWhenStorageUnconfiguredRejectsNonNullResumeUrlButAllowsNullAndNameUpdate() {
        UserService unconfiguredUserService = new UserService(
                userRepository,
                new ResumeUrlParser(new StorageProperties("", "", "resumes"))
        );
        User user = user(7L, SUPABASE_URL + "/storage/v1/object/resumes/7/" + VALID_UUID + ".pdf");
        doReturn(Optional.of(user)).when(userRepository).findById(7L);
        doReturn(user).when(userRepository).save(any(User.class));

        String ownUrl = SUPABASE_URL + "/storage/v1/object/resumes/7/" + VALID_UUID + ".pdf";
        assertThatThrownBy(() -> unconfiguredUserService.updateCurrentProfile(
                7L, new UpdateProfileRequest("Alice", ownUrl)
        ))
                .isInstanceOf(BadRequestException.class)
                .satisfies(ex -> {
                    BadRequestException bre = (BadRequestException) ex;
                    assertThat(bre.getFieldErrors()).hasSize(1);
                    assertThat(bre.getFieldErrors().getFirst().field()).isEqualTo("resumeUrl");
                });

        UserProfileResponse cleared = unconfiguredUserService.updateCurrentProfile(
                7L, new UpdateProfileRequest("Alice Renamed", null)
        );
        assertThat(cleared.name()).isEqualTo("Alice Renamed");
        assertThat(cleared.resumeUrl()).isNull();
    }

    private User user(Long id, String resumeUrl) {
        return User.builder()
                .id(id)
                .name("Alice")
                .email("alice@example.com")
                .passwordHash("hash")
                .role(Role.STUDENT)
                .resumeUrl(resumeUrl)
                .blocked(false)
                .createdAt(Instant.parse("2026-12-01T10:00:00Z"))
                .build();
    }
}
