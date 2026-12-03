package com.jobportal.common;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Standard paginated response wrapper matching the API specification.
 *
 * @param <T> type of items in the page content
 */
public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages
) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
