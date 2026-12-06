package com.jobportal.company;

import com.jobportal.common.ConflictException;
import com.jobportal.common.NotFoundException;
import com.jobportal.user.User;
import com.jobportal.user.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Service handling retrieval, creation, and updates of a recruiter's company profile.
 */
@Service
public class CompanyService {

    private final CompanyRepository companyRepository;
    private final UserRepository userRepository;

    public CompanyService(CompanyRepository companyRepository, UserRepository userRepository) {
        this.companyRepository = companyRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public CompanyResponse getMyCompany(Long recruiterId) {
        Company company = companyRepository.findByRecruiterId(recruiterId)
                .orElseThrow(() -> new NotFoundException("Company profile not found"));
        return CompanyResponse.from(company);
    }

    @Transactional
    public CompanyUpsertResult upsertMyCompany(Long recruiterId, CompanyRequest request) {
        return companyRepository.findByRecruiterId(recruiterId)
                .map(existing -> new CompanyUpsertResult(updateExisting(existing, request), false))
                .orElseGet(() -> new CompanyUpsertResult(createCompany(recruiterId, request), true));
    }

    private CompanyResponse createCompany(Long recruiterId, CompanyRequest request) {
        User recruiter = userRepository.findById(recruiterId)
                .orElseThrow(() -> new NotFoundException("User not found"));

        Company company = Company.builder()
                .recruiter(recruiter)
                .name(request.name())
                .website(request.website())
                .description(request.description())
                .location(request.location())
                .createdAt(Instant.now())
                .build();

        try {
            Company saved = companyRepository.saveAndFlush(company);
            return CompanyResponse.from(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ConflictException("Company profile already exists");
        }
    }

    private CompanyResponse updateExisting(Company company, CompanyRequest request) {
        company.setName(request.name());
        company.setWebsite(request.website());
        company.setDescription(request.description());
        company.setLocation(request.location());
        Company saved = companyRepository.save(company);
        return CompanyResponse.from(saved);
    }

    /**
     * Pairs a company response with whether the record was newly created or updated.
     */
    public record CompanyUpsertResult(CompanyResponse company, boolean created) {
    }
}
