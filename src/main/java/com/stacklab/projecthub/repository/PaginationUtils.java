package com.stacklab.projecthub.repository;

import com.stacklab.projecthub.dto.common.PagedResponse;
import com.stacklab.projecthub.exception.ApiException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class PaginationUtils {

    private PaginationUtils() {
    }

    public static Pageable buildPageable(
            int page,
            int size,
            String sortBy,
            String sortDir,
            String defaultSortBy,
            Map<String, String> allowedSortFields) {
        if (page < 0) {
            throw ApiException.badRequest("INVALID_PAGINATION", "Page index must be 0 or greater");
        }
        if (size < 1 || size > 100) {
            throw ApiException.badRequest("INVALID_PAGINATION", "Page size must be between 1 and 100");
        }

        String requestedSort = (sortBy == null || sortBy.isBlank()) ? defaultSortBy : sortBy.trim();
        String mappedProperty = allowedSortFields.get(requestedSort);
        if (mappedProperty == null) {
            throw ApiException.badRequest(
                    "INVALID_SORT_FIELD",
                    "Invalid sort field '" + requestedSort + "'. Allowed fields: " + String.join(", ", allowedSortFields.keySet())
            );
        }

        String dirRaw = (sortDir == null || sortDir.isBlank()) ? "asc" : sortDir.trim().toLowerCase();
        Sort.Direction direction;
        if ("asc".equals(dirRaw)) {
            direction = Sort.Direction.ASC;
        } else if ("desc".equals(dirRaw)) {
            direction = Sort.Direction.DESC;
        } else {
            throw ApiException.badRequest("INVALID_SORT_DIRECTION", "Sort direction must be 'asc' or 'desc'");
        }

        List<Sort.Order> orders = new ArrayList<>();
        orders.add(new Sort.Order(direction, mappedProperty));
        if (!"id".equals(mappedProperty)) {
            orders.add(new Sort.Order(Sort.Direction.ASC, "id"));
        }
        return PageRequest.of(page, size, Sort.by(orders));
    }

    public static <T> PagedResponse<T> toPagedResponse(Page<T> page, String sortBy, String sortDir) {
        return new PagedResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.hasNext(),
                page.hasPrevious(),
                sortBy,
                sortDir
        );
    }
}
