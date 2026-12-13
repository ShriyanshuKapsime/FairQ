package com.fairqueue.core.model;

import java.util.Objects;

/**
 * Immutable record of an eligible request's fairness debt change when bypassed at an allocation opportunity.
 */
public final class BypassedDebtUpdate {

    private final String requestId;
    private final int debtBefore;
    private final int debtAfter;

    public BypassedDebtUpdate(String requestId, int debtBefore, int debtAfter) {
        this.requestId = Objects.requireNonNull(requestId, "requestId must not be null");
        this.debtBefore = debtBefore;
        this.debtAfter = debtAfter;
    }

    public String getRequestId() {
        return requestId;
    }

    public int getDebtBefore() {
        return debtBefore;
    }

    public int getDebtAfter() {
        return debtAfter;
    }
}
