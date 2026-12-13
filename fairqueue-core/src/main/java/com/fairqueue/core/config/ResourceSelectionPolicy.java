package com.fairqueue.core.config;

import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.ServiceResource;

import java.util.List;

/**
 * Strategy interface for selecting one resource among compatible available resources.
 *
 * <p>Resource selection is strictly separated from request priority calculation.
 */
public interface ResourceSelectionPolicy {

    /**
     * Human-readable name of this resource selection strategy.
     */
    String getName();

    /**
     * Selects a single resource from a non-empty list of compatible available resources.
     *
     * @param selectedRequest the winning request being assigned
     * @param compatibleAvailableResources compatible resources currently in {@code AVAILABLE} state
     * @return the chosen resource
     */
    ServiceResource selectResource(
            QueueRequest selectedRequest,
            List<ServiceResource> compatibleAvailableResources);
}
