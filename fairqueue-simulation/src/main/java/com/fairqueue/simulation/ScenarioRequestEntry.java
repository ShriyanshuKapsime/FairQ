package com.fairqueue.simulation;

import java.util.Objects;
import java.util.Set;

/**
 * Editable request entry within a {@link CustomScenario}.
 */
public record ScenarioRequestEntry(
        String requestId,
        String label,
        String serviceCategory,
        String priorityTier,
        Set<String> requiredCapabilities,
        long arrivalOffsetSeconds,
        long serviceDurationSeconds,
        String metadata) {

    public ScenarioRequestEntry {
        requestId = requestId == null ? "" : requestId.trim();
        label = label == null ? "" : label.trim();
        serviceCategory = serviceCategory == null ? "" : serviceCategory.trim();
        priorityTier = priorityTier == null ? "" : priorityTier.trim();
        Objects.requireNonNull(requiredCapabilities, "requiredCapabilities must not be null");
        requiredCapabilities = Set.copyOf(requiredCapabilities);
        metadata = metadata == null ? "" : metadata.trim();
    }
}
