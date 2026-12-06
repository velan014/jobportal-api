package com.jobportal.job;

import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Parameterized JPA {@link Specification} builders for public job search.
 */
public final class JobSpecifications {

    private JobSpecifications() {
    }

    public static Specification<Job> publicSearch(
            String keyword,
            String location,
            JobType jobType,
            ExperienceLevel experienceLevel,
            LocalDate today) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("status"), JobStatus.OPEN));
            predicates.add(cb.or(
                    cb.isNull(root.get("deadline")),
                    cb.greaterThanOrEqualTo(root.get("deadline"), today)
            ));

            String normalizedKeyword = normalizeFilter(keyword);
            if (normalizedKeyword != null) {
                String pattern = "%" + escapeLike(normalizedKeyword) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern, '\\'),
                        cb.like(cb.lower(root.get("description")), pattern, '\\')
                ));
            }

            String normalizedLocation = normalizeFilter(location);
            if (normalizedLocation != null) {
                String pattern = "%" + escapeLike(normalizedLocation) + "%";
                predicates.add(cb.like(cb.lower(root.get("location")), pattern, '\\'));
            }

            if (jobType != null) {
                predicates.add(cb.equal(root.get("jobType"), jobType));
            }

            if (experienceLevel != null) {
                predicates.add(cb.equal(root.get("experienceLevel"), experienceLevel));
            }

            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }

    static String escapeLike(String value) {
        return value
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    private static String normalizeFilter(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }
}
