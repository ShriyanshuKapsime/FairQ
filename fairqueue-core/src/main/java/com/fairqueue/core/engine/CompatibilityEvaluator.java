package com.fairqueue.core.engine;

import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;

import java.util.ArrayList;
import java.util.List;

/**
 * Evaluates hard resource compatibility constraints between requests and service resources.
 *
 * <p>Compatibility is strictly boolean: a resource is compatible with a request if and only if
 * the resource supports all capabilities required by the request.
 */
public final class CompatibilityEvaluator {

    /**
     * Returns whether {@code resource} possesses every capability required by {@code request},
     * regardless of whether the resource is currently {@link ResourceStatus#AVAILABLE}.
     */
    public boolean supportsCapabilities(QueueRequest request, ServiceResource resource) {
        return resource.supportsAll(request.getRequiredCapabilities());
    }

    /**
     * Returns whether {@code resource} is both {@link ResourceStatus#AVAILABLE} and capability-compatible
     * with {@code request}.
     */
    public boolean isEligible(QueueRequest request, ServiceResource resource) {
        return resource.getStatus() == ResourceStatus.AVAILABLE
                && supportsCapabilities(request, resource);
    }

    /**
     * Returns all currently available resources compatible with {@code request}.
     */
    public List<ServiceResource> findCompatibleAvailableResources(
            QueueRequest request,
            List<ServiceResource> resources) {
        List<ServiceResource> compatible = new ArrayList<>();
        for (ServiceResource resource : resources) {
            if (isEligible(request, resource)) {
                compatible.add(resource);
            }
        }
        return List.copyOf(compatible);
    }
}
