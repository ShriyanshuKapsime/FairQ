package com.fairqueue.core.config;

import com.fairqueue.core.exception.ResourceUnavailableException;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.ServiceResource;

import java.util.Comparator;
import java.util.List;

/**
 * Selects the least-utilized compatible available resource.
 *
 * <p>Ordering: lowest {@code totalBusyMillis}, then lowest {@code completedCount},
 * then lexicographical {@code resourceId}. Strictly independent of request priority.
 */
public final class LeastUtilizedCompatiblePolicy implements ResourceSelectionPolicy {

    private static final Comparator<ServiceResource> LEAST_UTILIZED_COMPARATOR =
            Comparator.comparingLong(ServiceResource::getTotalBusyMillis)
                    .thenComparingLong(ServiceResource::getCompletedCount)
                    .thenComparing(ServiceResource::getResourceId);

    @Override
    public String getName() {
        return "Least Utilized Compatible";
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
                .min(LEAST_UTILIZED_COMPARATOR)
                .orElseThrow();
    }
}
