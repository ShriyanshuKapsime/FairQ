package com.fairqueue.core.integration;

import java.util.Objects;
import java.util.Set;

/**
 * Domain-independent specification for a request category or sample request in a {@link DomainProfile}.
 */
public record DomainRequestSpec(
        String requestId,
        String label,
        String serviceCategory,
        String priorityTier,
        Set<String> requiredCapabilities,
        long simulatedArrivalOffsetSeconds,
        long simulatedServiceDurationSeconds) {

    public DomainRequestSpec {
        if (requestId == null || requestId.isBlank()) {
            throw new IllegalArgumentException("requestId must not be null or blank");
        }
        if (label == null || label.isBlank()) {
            throw new IllegalArgumentException("label must not be null or blank");
        }
        if (serviceCategory == null || serviceCategory.isBlank()) {
            throw new IllegalArgumentException("serviceCategory must not be null or blank");
        }
        if (priorityTier == null || priorityTier.isBlank()) {
            throw new IllegalArgumentException("priorityTier must not be null or blank");
        }
        Objects.requireNonNull(requiredCapabilities, "requiredCapabilities must not be null");
        requiredCapabilities = Set.copyOf(requiredCapabilities);
        if (simulatedArrivalOffsetSeconds < 0) {
            throw new IllegalArgumentException("simulatedArrivalOffsetSeconds must be >= 0");
        }
        if (simulatedServiceDurationSeconds <= 0) {
            throw new IllegalArgumentException("simulatedServiceDurationSeconds must be > 0");
        }
    }
}
