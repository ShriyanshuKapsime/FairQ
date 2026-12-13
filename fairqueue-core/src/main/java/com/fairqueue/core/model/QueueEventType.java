package com.fairqueue.core.model;

/**
 * Engine-recorded lifecycle, eligibility, allocation, and fairness-debt event types.
 */
public enum QueueEventType {
    REQUEST_REGISTERED,
    ELIGIBLE_AT_OPPORTUNITY,
    INELIGIBLE_AT_OPPORTUNITY,
    REQUEST_BYPASSED_DEBT_UPDATED,
    REQUEST_ASSIGNED,
    SERVICE_STARTED,
    SERVICE_COMPLETED,
    REQUEST_CANCELLED,
    REQUEST_EXPIRED
}
