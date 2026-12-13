package com.fairqueue.core.exception;

import com.fairqueue.core.model.RequestStatus;

/**
 * Thrown when an operation attempts an illegal request lifecycle state transition.
 */
public class InvalidStateTransitionException extends FairQueueException {

    private final String requestId;
    private final RequestStatus currentStatus;
    private final RequestStatus attemptedStatus;

    public InvalidStateTransitionException(
            String requestId,
            RequestStatus currentStatus,
            RequestStatus attemptedStatus) {
        super("Illegal lifecycle transition for request '" + requestId + "': "
                + currentStatus + " -> " + attemptedStatus);
        this.requestId = requestId;
        this.currentStatus = currentStatus;
        this.attemptedStatus = attemptedStatus;
    }

    public String getRequestId() {
        return requestId;
    }

    public RequestStatus getCurrentStatus() {
        return currentStatus;
    }

    public RequestStatus getAttemptedStatus() {
        return attemptedStatus;
    }
}
