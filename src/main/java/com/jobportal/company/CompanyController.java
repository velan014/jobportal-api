package com.jobportal.company;

import com.jobportal.security.UserPrincipal;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST controller exposing company profile endpoints for authenticated recruiters.
 */
@RestController
@RequestMapping("/api/companies")
@PreAuthorize("hasRole('RECRUITER')")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @GetMapping("/me")
    public CompanyResponse getMyCompany(@AuthenticationPrincipal UserPrincipal principal) {
        return companyService.getMyCompany(principal.getId());
    }

    @PutMapping("/me")
    public ResponseEntity<CompanyResponse> upsertMyCompany(
            @AuthenticationPrincipal UserPrincipal principal,
            @Valid @RequestBody CompanyRequest request) {
        CompanyService.CompanyUpsertResult result =
                companyService.upsertMyCompany(principal.getId(), request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.company());
    }
}
