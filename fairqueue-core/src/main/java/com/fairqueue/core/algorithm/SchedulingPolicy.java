package com.fairqueue.core.algorithm;

import com.fairqueue.core.engine.SchedulingContext;

/**
 * Pure candidate selection contract implemented by all queue scheduling policies.
 *
 * <p>Implementations must remain stateless with respect to queue mutations and must never
 * directly modify request status, resources, or fairness debt.
 */
public interface SchedulingPolicy {

    /**
     * Returns the display name of this scheduling policy.
     */
    String getName();

    /**
     * Selects the next eligible candidate request from {@code context}.
     *
     * @param context read-only snapshot of eligible waiting requests and available compatible resources
     * @return pure selection decision and per-candidate breakdown
     */
    PolicySelection selectCandidate(SchedulingContext context);
}
