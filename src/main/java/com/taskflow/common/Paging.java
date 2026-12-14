package com.taskflow.common;

import com.taskflow.common.exception.ApiException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Guards incoming pagination parameters.
 *
 * <p>Spring Data accepts any string as a sort property and only fails deep
 * inside Hibernate (a 500 for the caller). Validating against a whitelist
 * turns that into a clear 400 and blocks sorting by lazy associations.</p>
 */
public final class Paging {

    public static final int MAX_PAGE_SIZE = 100;

    private Paging() {
    }

    public static void validate(Pageable pageable, List<String> allowedSortFields) {
        if (pageable.getPageSize() < 1 || pageable.getPageSize() > MAX_PAGE_SIZE) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "Page size must be between 1 and " + MAX_PAGE_SIZE);
        }

        for (Sort.Order order : pageable.getSort()) {
            if (!allowedSortFields.contains(order.getProperty())) {
                throw new ApiException(HttpStatus.BAD_REQUEST,
                        "Unknown sort field '" + order.getProperty()
                                + "'. Allowed fields: " + String.join(", ", allowedSortFields));
            }
        }
    }
}
