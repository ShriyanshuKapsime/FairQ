package com.fairqueue.api.error;

import java.time.Instant;
import java.util.List;

/**
 * Consistent JSON error envelope returned for all 4xx and 5xx REST responses.
 */
public record ApiError(
        Instant timestamp,
        int status,
        String error,
        String code,
        String message,
        String path,
        List<String> details) {

    public static ApiError of(int status, String code, String message, String path, List<String> details) {
        return new ApiError(
                Instant.now(),
                status,
                code,
                code,
                message,
                path,
                details == null ? List.of() : List.copyOf(details));
    }
}
