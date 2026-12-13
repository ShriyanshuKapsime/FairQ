package com.fairqueue.core.integration;

import java.util.Objects;
import java.util.Set;

/**
 * Domain-independent specification for a resource template in a {@link DomainProfile}.
 */
public record DomainResourceSpec(
        String resourceId,
        String displayName,
        Set<String> capabilities,
        String roleDescription) {

    public DomainResourceSpec {
        if (resourceId == null || resourceId.isBlank()) {
            throw new IllegalArgumentException("resourceId must not be null or blank");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new IllegalArgumentException("displayName must not be null or blank");
        }
        Objects.requireNonNull(capabilities, "capabilities must not be null");
        capabilities = Set.copyOf(capabilities);
        roleDescription = roleDescription == null ? "" : roleDescription.trim();
    }
}
