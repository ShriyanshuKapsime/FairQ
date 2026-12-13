package com.fairqueue.core.model;

/**
 * Distinct outcomes of a single {@code QueueEngine.allocateNext()} opportunity.
 */
public enum AllocationOutcome {
    /**
     * No requests were in {@link RequestStatus#WAITING} status.
     */
    NO_WAITING_REQUESTS,

    /**
     * Waiting requests existed, but none were compatible with any currently {@link ResourceStatus#AVAILABLE} resource.
     */
    NO_COMPATIBLE_RESOURCE,

    /**
     * A waiting request was atomically assigned to a compatible available resource.
     */
    ALLOCATED
}
