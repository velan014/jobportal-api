package com.jobportal.application;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * Spring Data JPA repository for {@link Application} persistence, counts, and status transitions.
 */
public interface ApplicationRepository extends JpaRepository<Application, Long> {

    boolean existsByJobIdAndStudentId(Long jobId, Long studentId);

    @EntityGraph(attributePaths = {"job", "job.company"})
    Page<Application> findByStudentId(Long studentId, Pageable pageable);

    @EntityGraph(attributePaths = {"student"})
    Page<Application> findByJobId(Long jobId, Pageable pageable);

    @EntityGraph(attributePaths = {"student"})
    Page<Application> findByJobIdAndStatus(Long jobId, ApplicationStatus status, Pageable pageable);

    @Query("""
            SELECT a
            FROM Application a
            JOIN FETCH a.student
            JOIN FETCH a.job j
            JOIN FETCH j.company
            WHERE a.id = :id
            """)
    Optional<Application> findByIdWithDetails(@Param("id") Long id);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE Application a
            SET a.status = :newStatus,
                a.updatedAt = :updatedAt
            WHERE a.id = :id AND a.status = :expectedStatus
            """)
    int updateStatusIfCurrent(
            @Param("id") Long id,
            @Param("expectedStatus") ApplicationStatus expectedStatus,
            @Param("newStatus") ApplicationStatus newStatus,
            @Param("updatedAt") Instant updatedAt
    );

    @Query("""
            SELECT new com.jobportal.application.JobApplicantCount(a.job.id, COUNT(a))
            FROM Application a
            WHERE a.job.id IN :jobIds
            GROUP BY a.job.id
            """)
    List<JobApplicantCount> countByJobIds(@Param("jobIds") Collection<Long> jobIds);

    @Query("""
            SELECT COUNT(a) > 0
            FROM Application a
            JOIN a.job j
            JOIN j.company c
            WHERE a.resumeUrl = :resumeUrl AND c.recruiterId = :recruiterId
            """)
    boolean existsByResumeUrlAndJobCompanyRecruiterId(
            @Param("resumeUrl") String resumeUrl,
            @Param("recruiterId") Long recruiterId
    );
}
