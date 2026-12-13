package com.fairqueue.core.model;

import com.fairqueue.core.exception.InvalidRequestException;

import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Immutable representation of a service resource managed by {@code QueueEngine}.
 */
public final class ServiceResource {

    private final String resourceId;
    private final String displayName;
    private final Set<String> capabilities;
    private final ResourceStatus status;
    private final String currentRequestId;
    private final long completedCount;
    private final long totalBusyMillis;

    private ServiceResource(
            String resourceId,
            String displayName,
            Set<String> capabilities,
            ResourceStatus status,
            String currentRequestId,
            long completedCount,
            long totalBusyMillis) {
        this.resourceId = resourceId;
        this.displayName = displayName;
        this.capabilities = capabilities;
        this.status = status;
        this.currentRequestId = currentRequestId;
        this.completedCount = completedCount;
        this.totalBusyMillis = totalBusyMillis;
    }

    /**
     * Creates a new {@link ResourceStatus#AVAILABLE} resource definition.
     */
    public static ServiceResource create(String resourceId, String displayName, Set<String> capabilities) {
        return snapshot(resourceId, displayName, capabilities, ResourceStatus.AVAILABLE, null, 0L, 0L);
    }

    /**
     * Creates an immutable snapshot representing engine-managed resource state.
     */
    public static ServiceResource snapshot(
            String resourceId,
            String displayName,
            Set<String> capabilities,
            ResourceStatus status,
            String currentRequestId,
            long completedCount,
            long totalBusyMillis) {
        if (resourceId == null || resourceId.isBlank()) {
            throw new InvalidRequestException("Resource ID must not be null or blank");
        }
        if (displayName == null || displayName.isBlank()) {
            throw new InvalidRequestException("Resource display name must not be null or blank");
        }
        if (capabilities == null) {
            throw new InvalidRequestException("Resource capabilities set must not be null");
        }
        Objects.requireNonNull(status, "Resource status must not be null");
        Set<String> cleaned = new LinkedHashSet<>();
        for (String capability : capabilities) {
            if (capability == null || capability.isBlank()) {
                throw new InvalidRequestException("Resource capability entries must not be null or blank");
            }
            cleaned.add(capability.trim());
        }
        if (cleaned.isEmpty()) {
            throw new InvalidRequestException("Resource '" + resourceId + "' must declare at least one capability");
        }
        return new ServiceResource(
                resourceId.trim(),
                displayName.trim(),
                Set.copyOf(cleaned),
                status,
                currentRequestId,
                Math.max(0L, completedCount),
                Math.max(0L, totalBusyMillis)
        );
    }

    public boolean supportsAll(Set<String> requiredCapabilities) {
        return capabilities.containsAll(requiredCapabilities);
    }

    public String getResourceId() {
        return resourceId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Set<String> getCapabilities() {
        return capabilities;
    }

    public ResourceStatus getStatus() {
        return status;
    }

    public Optional<String> getCurrentRequestId() {
        return Optional.ofNullable(currentRequestId);
    }

    public long getCompletedCount() {
        return completedCount;
    }

    public long getTotalBusyMillis() {
        return totalBusyMillis;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ServiceResource that)) return false;
        return Objects.equals(resourceId, that.resourceId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(resourceId);
    }

    @Override
    public String toString() {
        return "ServiceResource{"
                + "id='" + resourceId + '\''
                + ", status=" + status
                + ", capabilities=" + capabilities
                + ", currentRequestId='" + currentRequestId + '\''
                + '}';
    }
}
