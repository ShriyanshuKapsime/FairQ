package com.fairqueue.core.engine;

import com.fairqueue.core.algorithm.SchedulingPolicy;
import com.fairqueue.core.config.QueueProfile;
import com.fairqueue.core.config.ResourceSelectionPolicy;
import com.fairqueue.core.model.AllocationResult;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.QueueSnapshot;
import com.fairqueue.core.model.ResourceStatus;
import com.fairqueue.core.model.ServiceResource;

/**
 * Public core API for managing requests, resources, lifecycle transitions, runtime policy updates,
 * and atomic allocations.
 *
 * <p>Implementations exclusively own all mutable queue state and return immutable snapshots.
 */
public interface QueueEngine {

    /**
     * Registers a new waiting request into the engine and stamps its engine-owned arrival timestamp.
     */
    QueueRequest register(QueueRequest request);

    /**
     * Registers a new available service resource with its supported capabilities.
     */
    ServiceResource registerResource(ServiceResource resource);

    /**
     * Executes one discrete allocation opportunity, transitioning a selected eligible request
     * from {@code WAITING} to {@code ASSIGNED} and occupying a compatible resource.
     */
    AllocationResult allocateNext();

    /**
     * Explicitly transitions an {@code ASSIGNED} request to {@code SERVING} and clears its fairness debt.
     */
    QueueRequest startService(String requestId);

    /**
     * Completes a {@code SERVING} request and releases its occupied resource back to {@code AVAILABLE}.
     */
    QueueRequest complete(String requestId);

    /**
     * Cancels a {@code WAITING}, {@code ASSIGNED}, or {@code SERVING} request, releasing any assigned resource.
     */
    QueueRequest cancel(String requestId);

    /**
     * Marks a {@code WAITING} request as {@code EXPIRED}.
     */
    QueueRequest expire(String requestId);

    /**
     * Toggles an idle resource between {@code AVAILABLE} and {@code OFFLINE}.
     */
    ServiceResource setResourceStatus(String resourceId, ResourceStatus targetStatus);

    /**
     * Safely switches the active scheduling policy used for subsequent allocations.
     */
    void setSchedulingPolicy(SchedulingPolicy schedulingPolicy);

    /**
     * Safely switches the active resource-selection strategy used for subsequent allocations.
     */
    void setResourceSelectionPolicy(ResourceSelectionPolicy resourceSelectionPolicy);

    /**
     * Safely replaces the active validated {@link QueueProfile}.
     */
    void updateProfile(QueueProfile profile);

    /**
     * Clears all requests, resources, decision records, and timeline events while keeping active policies.
     */
    void reset();

    /**
     * Registers an event listener notified after engine state or policy changes.
     */
    void addListener(EngineEventListener listener);

    /**
     * Unregisters a previously added listener.
     */
    void removeListener(EngineEventListener listener);

    /**
     * Returns an immutable point-in-time snapshot of all requests, resources, decision history, and timeline events.
     */
    QueueSnapshot getSnapshot();

    /**
     * Returns the active scheduling policy.
     */
    SchedulingPolicy getSchedulingPolicy();

    /**
     * Returns the active validated queue profile.
     */
    QueueProfile getProfile();
}
