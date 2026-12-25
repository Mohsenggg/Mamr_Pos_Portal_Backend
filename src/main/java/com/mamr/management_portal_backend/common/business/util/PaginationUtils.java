package com.mamr.management_portal_backend.common.business.util;

import com.mamr.management_portal_backend.common.business.exception.BadRequestException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Set;

public final class PaginationUtils {

    public static final int DEFAULT_MAX_PAGE_SIZE = 100;

    private PaginationUtils() {
    }

    public static Pageable normalize(Pageable pageable, int defaultSize, Sort defaultSort, Set<String> allowedSortFields) {
        return normalize(pageable, defaultSize, DEFAULT_MAX_PAGE_SIZE, defaultSort, allowedSortFields);
    }

    // Normalizes page/size bounds, validates requested sort properties, and applies fallback sort
    public static Pageable normalize(Pageable pageable, int defaultSize, int maxSize, Sort defaultSort, Set<String> allowedSortFields) {
        int effectiveMax = Math.max(maxSize, 1);
        int effectiveDefaultSize = Math.min(Math.max(defaultSize, 1), effectiveMax);
        Sort fallbackSort = defaultSort != null ? defaultSort : Sort.unsorted();

        if (pageable == null || pageable.isUnpaged()) {
            return PageRequest.of(0, effectiveDefaultSize, fallbackSort);
        }

        int safePage = Math.max(pageable.getPageNumber(), 0);
        int requestedSize = pageable.getPageSize() > 0 ? pageable.getPageSize() : effectiveDefaultSize;
        int safeSize = Math.min(requestedSize, effectiveMax);

        Sort sort = pageable.getSort().isSorted() ? pageable.getSort() : fallbackSort;
        validateSortFields(sort, allowedSortFields);

        return PageRequest.of(safePage, safeSize, sort);
    }

    private static void validateSortFields(Sort sort, Set<String> allowedSortFields) {
        if (sort == null || sort.isUnsorted() || allowedSortFields == null || allowedSortFields.isEmpty()) {
            return;
        }
        for (Sort.Order order : sort) {
            if (!allowedSortFields.contains(order.getProperty())) {
                throw new BadRequestException("Unsupported sort field: " + order.getProperty());
            }
        }
    }
}
