package com.fairqueue.core.config;

import com.fairqueue.core.exception.ResourceUnavailableException;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.ServiceResource;

import java.util.Comparator;
import java.util.List;

/**
 * Selects the most capability-specific compatible available resource so multi-capability
 * generalist resources remain available for constrained requests.
 *
 * <p>Ordering: smallest capability set size, then lowest {@code totalBusyMillis},
 * then lowest {@code completedCount}, then lexicographical {@code resourceId}.
 * Strictly independent of request priority.
 */
public final class CapabilitySpecificityFirstPolicy implements ResourceSelectionPolicy {

    private static final Comparator<ServiceResource> SPECIFICITY_FIRST_COMPARATOR =
            Comparator.comparingInt((ServiceResource resource) -> resource.getCapabilities().size())
                    .thenComparingLong(ServiceResource::getTotalBusyMillis)
                    .thenComparingLong(ServiceResource::getCompletedCount)
                    .thenComparing(ServiceResource::getResourceId);

    @Override
    public String getName() {
        return "Capability Specificity First";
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
                .min(SPECIFICITY_FIRST_COMPARATOR)
                .orElseThrow();
    }
}
