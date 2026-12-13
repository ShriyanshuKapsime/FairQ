package com.fairqueue.core.algorithm;

import com.fairqueue.core.config.FairnessPolicyConfig;
import com.fairqueue.core.exception.InvalidStateTransitionException;
import com.fairqueue.core.model.QueueRequest;
import com.fairqueue.core.model.RequestStatus;

import java.util.Objects;

/**
 * Centralized manager for postponement-based fairness debt.
 *
 * <p>Debt Update Sequence (invoked exclusively by the core engine):
 * <ol>
 *   <li>During {@code allocateNext()}, after evaluating hard resource compatibility for opportunity {@code k},
 *       all waiting requests that were eligible for at least one available resource but NOT selected
 *       receive one increment via {@link #incrementOnBypass(QueueRequest, FairnessPolicyConfig)}:
 *       {@code D(i, k+1) = min(Dmax, D(i, k) + incrementStep)}.</li>
 *   <li>Waiting requests that were ineligible (incompatible with all currently available resources)
 *       receive zero increment and retain their prior debt.</li>
 *   <li>When the winning request transitions {@code WAITING -> ASSIGNED}, its accrued debt is preserved
 *       until service actually starts.</li>
 *   <li>When {@code startService(requestId)} transitions {@code ASSIGNED -> SERVING}, the engine clears
 *       the request's debt to {@code 0} via {@link #clearOnServiceStart(QueueRequest)}.</li>
 * </ol>
 *
 * <p>Individual {@link SchedulingPolicy} implementations may only read normalized debt via
 * {@link #normalizeDebt(int, FairnessPolicyConfig)} and must never mutate debt.
 */
public final class FairnessDebtManager {

    /**
     * Normalizes raw debt {@code D(i)} into {@code F(i) = min(1.0, D(i) / Dmax)}.
     */
    public double normalizeDebt(int rawDebt, FairnessPolicyConfig config) {
        Objects.requireNonNull(config, "config must not be null");
        if (rawDebt <= 0) {
            return 0.0;
        }
        return Math.min(1.0, (double) rawDebt / config.getMaxDebt());
    }

    /**
     * Returns a new immutable snapshot for an eligible bypassed {@code WAITING} request with
     * debt incremented by {@code incrementStep}, capped at {@code Dmax}.
     */
    public QueueRequest incrementOnBypass(QueueRequest eligibleBypassedRequest, FairnessPolicyConfig config) {
        Objects.requireNonNull(eligibleBypassedRequest, "eligibleBypassedRequest must not be null");
        Objects.requireNonNull(config, "config must not be null");
        if (eligibleBypassedRequest.getStatus() != RequestStatus.WAITING) {
            throw new InvalidStateTransitionException(
                    eligibleBypassedRequest.getRequestId(),
                    eligibleBypassedRequest.getStatus(),
                    RequestStatus.WAITING);
        }
        int nextDebt = Math.min(
                config.getMaxDebt(),
                eligibleBypassedRequest.getFairnessDebt() + config.getIncrementStep());
        return QueueRequest.snapshot(
                eligibleBypassedRequest.getRequestId(),
                eligibleBypassedRequest.getServiceCategory(),
                eligibleBypassedRequest.getLabel(),
                eligibleBypassedRequest.getRequiredCapabilities(),
                eligibleBypassedRequest.getNormalizedUrgency(),
                eligibleBypassedRequest.getStatus(),
                eligibleBypassedRequest.getArrivalTimestamp(),
                eligibleBypassedRequest.getAssignedTimestamp().orElse(null),
                eligibleBypassedRequest.getServiceStartTimestamp().orElse(null),
                eligibleBypassedRequest.getTerminalTimestamp().orElse(null),
                eligibleBypassedRequest.getAssignedResourceId().orElse(null),
                nextDebt
        );
    }

    /**
     * Returns a new immutable snapshot with fairness debt cleared to {@code 0} upon starting service.
     */
    public QueueRequest clearOnServiceStart(QueueRequest servingRequest) {
        Objects.requireNonNull(servingRequest, "servingRequest must not be null");
        return QueueRequest.snapshot(
                servingRequest.getRequestId(),
                servingRequest.getServiceCategory(),
                servingRequest.getLabel(),
                servingRequest.getRequiredCapabilities(),
                servingRequest.getNormalizedUrgency(),
                servingRequest.getStatus(),
                servingRequest.getArrivalTimestamp(),
                servingRequest.getAssignedTimestamp().orElse(null),
                servingRequest.getServiceStartTimestamp().orElse(null),
                servingRequest.getTerminalTimestamp().orElse(null),
                servingRequest.getAssignedResourceId().orElse(null),
                0
        );
    }
}
