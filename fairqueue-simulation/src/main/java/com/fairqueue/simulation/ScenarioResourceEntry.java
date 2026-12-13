package com.fairqueue.simulation;

import java.util.Objects;
import java.util.Set;

/**
 * Editable resource entry within a {@link CustomScenario}.
 */
public record ScenarioResourceEntry(
        String resourceId,
        String displayName,
        String resourceType,
        Set<String> capabilities,
        boolean available,
        String notes) {

    public ScenarioResourceEntry {
        resourceId = resourceId == null ? "" : resourceId.trim();
        displayName = displayName == null ? "" : displayName.trim();
        resourceType = resourceType == null ? "" : resourceType.trim();
        Objects.requireNonNull(capabilities, "capabilities must not be null");
        capabilities = Set.copyOf(capabilities);
        notes = notes == null ? "" : notes.trim();
    }
}
