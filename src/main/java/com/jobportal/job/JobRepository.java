package com.jobportal.job;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Job} queries and specifications.
 */
public interface JobRepository extends JpaRepository<Job, Long>, JpaSpecificationExecutor<Job> {

    @Override
    @EntityGraph(attributePaths = "company")
    Page<Job> findAll(Specification<Job> spec, Pageable pageable);

    @Query("SELECT j FROM Job j JOIN FETCH j.company WHERE j.id = :id")
    Optional<Job> findByIdWithCompany(@Param("id") Long id);

    @EntityGraph(attributePaths = "company")
    Page<Job> findByCompanyRecruiterId(Long recruiterId, Pageable pageable);

    @EntityGraph(attributePaths = "company")
    Page<Job> findByCompanyRecruiterIdAndStatus(Long recruiterId, JobStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "company")
    Page<Job> findByStatus(JobStatus status, Pageable pageable);

    @EntityGraph(attributePaths = "company")
    Optional<Job> findWithCompanyById(Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Job j
            SET j.status = :newStatus,
                j.rejectionReason = :rejectionReason,
                j.updatedAt = :updatedAt
            WHERE j.id = :id AND j.status = :expectedStatus
            """)
    int updateStatusIfCurrent(
            @Param("id") Long id,
            @Param("expectedStatus") JobStatus expectedStatus,
            @Param("newStatus") JobStatus newStatus,
            @Param("rejectionReason") String rejectionReason,
            @Param("updatedAt") Instant updatedAt
    );
}
