package com.fairqueue.core.model;

import com.fairqueue.core.exception.InvalidStateTransitionException;

import java.util.EnumSet;
import java.util.Set;

/**
 * Lifecycle states of a {@link QueueRequest} managed exclusively by {@code QueueEngine}.
 *
 * <p>Primary lifecycle path: {@code WAITING -> ASSIGNED -> SERVING -> COMPLETED}.
 */
public enum RequestStatus {
    WAITING,
    ASSIGNED,
    SERVING,
    COMPLETED,
    CANCELLED,
    EXPIRED;

    /**
     * Returns whether transitioning from this status to {@code target} is permitted.
     */
    public boolean canTransitionTo(RequestStatus target) {
        if (target == null || target == this) {
            return false;
        }
        return allowedTargets().contains(target);
    }

    /**
     * Validates the transition and throws {@link InvalidStateTransitionException} if illegal.
     */
    public void requireValidTransition(String requestId, RequestStatus target) {
        if (!canTransitionTo(target)) {
            throw new InvalidStateTransitionException(requestId, this, target);
        }
    }

    /**
     * Returns whether this status is terminal (no further transitions allowed).
     */
    public boolean isTerminal() {
        return this == COMPLETED || this == CANCELLED || this == EXPIRED;
    }

    private Set<RequestStatus> allowedTargets() {
        return switch (this) {
            case WAITING -> EnumSet.of(ASSIGNED, CANCELLED, EXPIRED);
            case ASSIGNED -> EnumSet.of(SERVING, CANCELLED);
            case SERVING -> EnumSet.of(COMPLETED, CANCELLED);
            case COMPLETED, CANCELLED, EXPIRED -> EnumSet.noneOf(RequestStatus.class);
        };
    }
}
