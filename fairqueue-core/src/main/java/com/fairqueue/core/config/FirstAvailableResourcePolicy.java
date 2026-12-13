package com.fairqueue.core.config;

import com.fairqueue.core.exception.ResourceUnavailableException;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.ServiceResource;

import java.util.Comparator;
import java.util.List;

/**
 * Baseline deterministic resource selection strategy choosing the first compatible
 * available resource ordered deterministically by resource ID.
 */
public final class FirstAvailableResourcePolicy implements ResourceSelectionPolicy {

    @Override
    public String getName() {
        return "First Available Compatible (Deterministic ID)";
    }

    @Override
    public ServiceResource selectResource(
            QueueRequest selectedRequest,
            List<ServiceResource> compatibleAvailableResources) {
        if (compatibleAvailableResources == null || compatibleAvailableResources.isEmpty()) {
            throw new ResourceUnavailableException(
                    "No compatible available resource for request '" + selectedRequest.getRequestId() + "'");
        }
        return compatibleAvailableResources.stream()
                .min(Comparator.comparing(ServiceResource::getResourceId))
                .orElseThrow();
    }
}
