package com.jobportal.company;

import com.jobportal.common.ConflictException;
import com.jobportal.common.NotFoundException;
import com.jobportal.user.Role;
import com.jobportal.user.User;
import com.jobportal.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link CompanyService} using Mockito mocks (no live database).
 */
@ExtendWith(MockitoExtension.class)
class CompanyServiceTest {

    @Mock
    private CompanyRepository companyRepository;

    @Mock
    private UserRepository userRepository;

    private CompanyService companyService;

    @BeforeEach
    void setUp() {
        companyService = new CompanyService(companyRepository, userRepository);
    }

    @Test
    void getMyCompanyReturnsCompanyWhenFound() {
        Company company = Company.builder()
                .id(10L)
                .name("Acme Corp")
                .website("https://acme.example.com")
                .description("Hiring engineers")
                .location("Austin, TX")
                .createdAt(Instant.parse("2026-12-01T10:00:00Z"))
                .build();
        when(companyRepository.findByRecruiterId(5L)).thenReturn(Optional.of(company));

        CompanyResponse response = companyService.getMyCompany(5L);

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.name()).isEqualTo("Acme Corp");
        assertThat(response.website()).isEqualTo("https://acme.example.com");
        assertThat(response.description()).isEqualTo("Hiring engineers");
        assertThat(response.location()).isEqualTo("Austin, TX");
        assertThat(response.createdAt()).isEqualTo(Instant.parse("2026-12-01T10:00:00Z"));
    }

    @Test
    void getMyCompanyThrowsNotFoundWhenMissing() {
        when(companyRepository.findByRecruiterId(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> companyService.getMyCompany(5L))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Company profile not found");
    }

    @Test
    void upsertMyCompanyCreatesNewCompanyAndNormalizesFields() {
        User recruiter = User.builder()
                .id(5L)
                .name("Recruiter")
                .email("recruiter@example.com")
                .passwordHash("hashed")
                .role(Role.RECRUITER)
                .blocked(false)
                .build();
        when(companyRepository.findByRecruiterId(5L)).thenReturn(Optional.empty());
        when(userRepository.findById(5L)).thenReturn(Optional.of(recruiter));
        when(companyRepository.saveAndFlush(any(Company.class))).thenAnswer(invocation -> {
            Company saved = invocation.getArgument(0);
            saved.setId(12L);
            return saved;
        });

        CompanyRequest request = new CompanyRequest(
                "  Acme Corp  ",
                "   ",
                "  Building developer tools  ",
                "   "
        );

        CompanyService.CompanyUpsertResult result = companyService.upsertMyCompany(5L, request);

        assertThat(result.created()).isTrue();
        assertThat(result.company().id()).isEqualTo(12L);
        assertThat(result.company().name()).isEqualTo("Acme Corp");
        assertThat(result.company().website()).isNull();
        assertThat(result.company().description()).isEqualTo("Building developer tools");
        assertThat(result.company().location()).isNull();
        assertThat(result.company().createdAt()).isNotNull();

        ArgumentCaptor<Company> captor = ArgumentCaptor.forClass(Company.class);
        verify(companyRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getRecruiter()).isSameAs(recruiter);
        assertThat(captor.getValue().getCreatedAt()).isNotNull();
    }

    @Test
    void upsertMyCompanyUpdatesExistingCompany() {
        Instant originalCreatedAt = Instant.parse("2026-12-01T08:00:00Z");
        Company existing = Company.builder()
                .id(12L)
                .name("Old Name")
                .website("https://old.example.com")
                .description("Old description")
                .location("NYC")
                .createdAt(originalCreatedAt)
                .build();
        when(companyRepository.findByRecruiterId(5L)).thenReturn(Optional.of(existing));
        when(companyRepository.save(any(Company.class))).thenAnswer(invocation -> invocation.getArgument(0));

        CompanyRequest request = new CompanyRequest(
                "  New Name ",
                " https://new.example.com ",
                "   ",
                " Remote "
        );

        CompanyService.CompanyUpsertResult result = companyService.upsertMyCompany(5L, request);

        assertThat(result.created()).isFalse();
        assertThat(result.company().id()).isEqualTo(12L);
        assertThat(result.company().name()).isEqualTo("New Name");
        assertThat(result.company().website()).isEqualTo("https://new.example.com");
        assertThat(result.company().description()).isNull();
        assertThat(result.company().location()).isEqualTo("Remote");
        assertThat(result.company().createdAt()).isEqualTo(originalCreatedAt);
    }

    @Test
    void upsertMyCompanyThrowsNotFoundWhenRecruiterDoesNotExist() {
        when(companyRepository.findByRecruiterId(99L)).thenReturn(Optional.empty());
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        CompanyRequest request = new CompanyRequest("Acme", null, null, null);

        assertThatThrownBy(() -> companyService.upsertMyCompany(99L, request))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("User not found");
    }

    @Test
    void upsertMyCompanyThrowsConflictOnConcurrentDuplicateCreate() {
        User recruiter = User.builder()
                .id(5L)
                .name("Recruiter")
                .email("recruiter@example.com")
                .passwordHash("hashed")
                .role(Role.RECRUITER)
                .blocked(false)
                .build();
        when(companyRepository.findByRecruiterId(5L)).thenReturn(Optional.empty());
        when(userRepository.findById(5L)).thenReturn(Optional.of(recruiter));
        when(companyRepository.saveAndFlush(any(Company.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate key value violates unique constraint"));

        CompanyRequest request = new CompanyRequest("Acme", null, null, null);

        assertThatThrownBy(() -> companyService.upsertMyCompany(5L, request))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Company profile already exists");
    }
}
